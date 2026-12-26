import { CivicflowComponent } from './civicflow.component';
import { request } from './portal-api';

describe('CivicFlow workspace', () => {
  let app: CivicflowComponent;
  let fetchSpy: jasmine.Spy;
  const pending = {
    id: 10, description: 'Repair the streetlight', managementType: 'Roads', departmentType: 'Works',
    status: 'Pending' as const, phoneNumber: '0000000000', userId: 1
  };

  function response(body: unknown, status = 200) {
    return Promise.resolve(new Response(JSON.stringify(body), { status }));
  }

  beforeEach(() => {
    app = new CivicflowComponent();
    app.profile = { id: 1, username: 'citizen', role: 'USER', roleType: '' };
    app.tickets = [pending, { ...pending, id: 11, status: 'In progress', description: 'Pothole' },
      { ...pending, id: 12, status: 'Resolved' }, { ...pending, id: 13, status: 'Closed' }];
    fetchSpy = spyOn(window, 'fetch').and.callFake(async (url, options) => {
      if (url === '/api/auth/csrf') return response({ token: 'test' });
      if (options?.method === 'DELETE') return response(null);
      return response([]);
    });
  });

  it('keeps every status count consistent with the corresponding filter', () => {
    expect(app.metrics.map(m => m.value)).toEqual([4, 1, 1, 1, 1]);
    for (const metric of app.metrics) {
      app.filter = metric.filter;
      expect(app.filtered.length).toBe(metric.value);
      if (app.filter !== 'All') expect(app.filtered[0].status).toBe(app.filter);
    }
  });

  it('applies the search to both the counts and the table', () => {
    app.search = '  POTHole ';
    expect(app.metrics.map(m => m.value)).toEqual([1, 0, 1, 0, 0]);
    app.filter = 'In progress';
    expect(app.filtered.map(t => t.id)).toEqual([11]);
    app.filter = 'Pending';
    expect(app.filtered).toEqual([]);
  });

  it('clears details, timeline and edit state on successful deletion', async () => {
    spyOn(window, 'confirm').and.returnValue(true);
    app.selected = pending;
    app.activity = [{ actor: 'citizen', message: 'Reported', createdAt: '2026-01-01' }];
    app.activityNote = 'draft';
    app.edit(pending);
    await app.remove(pending);
    expect(app.error).toBe('');
    expect(app.selected).toBeNull();
    expect(app.activity).toEqual([]);
    expect(app.activityNote).toBe('');
    expect(app.editing).toBe(0);
    expect(app.draft.description).toBe('');
  });

  it('leaves a ticket untouched if deletion is cancelled', async () => {
    spyOn(window, 'confirm').and.returnValue(false);
    app.selected = pending;
    await app.remove(pending);
    expect(fetchSpy).not.toHaveBeenCalled();
    expect(app.selected).toEqual(pending);
  });

  it('does not discard the selected ticket after a rejected deletion', async () => {
    spyOn(window, 'confirm').and.returnValue(true);
    fetchSpy.and.returnValues(response({ token: 'test' }), response(null, 403));
    app.selected = pending;
    await app.remove(pending);
    expect(app.error).toContain('permission');
    expect(app.selected).toEqual(pending);
    expect(app.tickets.length).toBe(4);
  });

  it('refreshes a conflicting status, keeps the note and does not replay the request', async () => {
    app.profile = { id: 2, username: 'officer', role: 'MANAGER', roleType: 'Roads' };
    app.selected = pending;
    app.activityNote = 'Repair assigned';
    fetchSpy.and.returnValues(response({ token: 'test' }), response(null, 409),
      response([{ ...pending, status: 'Resolved' }]), response([]), response([]));
    await app.postActivity('In progress');
    expect(app.selected?.status).toBe('Resolved');
    expect(app.error).toContain('grievance changed');
    expect(app.activityNote).toBe('Repair assigned');
    expect(fetchSpy.calls.allArgs().filter(args => args[1]?.method === 'POST').length).toBe(1);
  });

  it('reports duplicate usernames only during account creation', async () => {
    for (const path of ['/auth/register', '/management/add']) {
      fetchSpy.and.returnValues(response({ token: 'test' }), response(null, 409));
      await expectAsync(request(path, 'POST', {})).toBeRejectedWithError('This username already exists.');
    }
  });

  it('limits changes to the owner and reports only measured resolutions', () => {
    app.profile = {id:2, username:'Sam', role:'MANAGER', roleType:'Works'};
    expect(app.pages).not.toContain('Performance');
    expect(app.canWork({...pending, assignee:'Kim'})).toBeFalse();
    expect(app.canWork({...pending, assignee:'Sam'})).toBeTrue();
    app.profile = {id:3, username:'admin', role:'ADMIN', roleType:''};
    app.officers = [{username:'Sam', roleType:'Works'}, {username:'Kim', roleType:'Water'}];
    app.tickets = [{...pending, assignee:'Sam', dueAt:'2024-01-01T00:00:00Z'},
      {...pending, id:11, status:'Closed', resolvedBy:'Sam', startedAt:'2024-01-01T00:00:00Z',
        resolvedAt:'2024-01-01T10:00:00Z', dueAt:'2024-01-02T00:00:00Z'}];
    expect(app.eligible(pending).length).toBe(1);
    expect(app.reviewQueue.length).toBe(1);
    expect(app.performance[0]).toEqual(jasmine.objectContaining({open:1,late:1,resolved:1,hours:'10.0',met:100}));
    expect(app.performance[1].met).toBeNull();
  });

  it('resets filters and unsaved text when a session ends', async () => {
    app.search = 'streetlight';
    app.filter = 'Resolved';
    app.message = 'Unsent feedback';
    app.selected = pending;
    await app.logout();
    expect(app.profile).toBeNull();
    expect(app.selected).toBeNull();
    expect(app.message).toBe('');
    expect(app.filter).toBe('All');
    expect(app.search).toBe('');
  });
});
