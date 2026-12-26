import { ChangeDetectionStrategy, Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PortalError, request } from './portal-api';

interface Profile {
  id: number;
  username: string;
  role: 'USER' | 'MANAGER' | 'ADMIN';
  roleType: string;
}

const STATUSES = ['Pending', 'In progress', 'Resolved', 'Closed'] as const;
type Status = typeof STATUSES[number];
type Filter = Status | 'All';

interface Ticket {
  id: number;
  description: string;
  managementType: string;
  departmentType: string;
  phoneNumber: string;
  status: Status;
  userId: number;
}

interface Activity {
  actor: string;
  message: string;
  createdAt: string;
}

function emptyDraft() {
  return { description: '', managementType: '', departmentType: '', phoneNumber: '' };
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './civicflow.component.html'
})
export class CivicflowComponent implements OnInit {
  readonly filters: readonly Filter[] = ['All', ...STATUSES];
  profile: Profile | null = null;
  tickets: Ticket[] = [];
  feedback: {rating: number; message: string}[] = [];
  officers: {username: string; roleType: string}[] = [];
  updates: (Activity & {id: number})[] = [];
  selected: Ticket | null = null;
  activity: Activity[] = [];
  activityNote = '';
  page = 'Overview';
  search = '';
  filter: Filter = 'All';
  dark = false;
  busy = false;
  register = false;
  error = '';
  notice = '';
  username = '';
  password = '';
  fullName = '';
  email = '';
  editing = 0;
  draft = emptyDraft();
  officer = { username: '', password: '', roleType: '' };
  rating = 5;
  message = '';
  current = '';
  next = '';

  get pages() {
    const extra = this.profile?.role === 'ADMIN' ? ['Officers', 'Feedback']
      : this.profile?.role === 'USER' ? ['Feedback'] : [];
    return ['Overview', 'Grievances', 'Updates', 'Analytics', ...extra, 'Settings'];
  }

  get departmentStats() {
    const counts = new Map<string, number>();
    for (const t of this.tickets) {
      counts.set(t.departmentType, (counts.get(t.departmentType) || 0) + 1);
    }
    return Array.from(counts, ([name, count]) => ({ name, count }))
      .sort((a, b) => b.count - a.count);
  }

  private get matchingTickets() {
    const query = this.search.trim().toLowerCase();
    if (!query) return this.tickets;
    return this.tickets.filter(t =>
      ('GRV-' + t.id + ' ' + t.description + ' ' + t.departmentType).toLowerCase().includes(query));
  }

  private byStatus(tickets: Ticket[], filter: Filter) {
    return filter === 'All' ? tickets : tickets.filter(t => t.status === filter);
  }

  get metrics() {
    const matches = this.matchingTickets;
    return this.filters.map(filter => ({
      filter,
      label: filter === 'All' ? 'All grievances' : filter,
      value: this.byStatus(matches, filter).length
    }));
  }

  trackMetric(_index: number, metric: {filter: Filter}) {
    return metric.filter;
  }

  get filtered() {
    return this.byStatus(this.matchingTickets, this.filter);
  }

  transitions(t: Ticket): Status[] {
    if (this.profile?.role === 'USER') return t.status === 'Resolved' ? ['Closed', 'Pending'] : [];
    if (t.status === 'Pending') return ['In progress', 'Resolved'];
    return t.status === 'In progress' ? ['Resolved'] : [];
  }

  async ngOnInit() {
    await this.run(async () => {
      try {
        this.profile = await request<Profile>('/auth/me');
      } catch (error) {
        if (error instanceof PortalError && error.status === 401) return;
        throw error;
      }
      await this.loadWorkspace();
    });
  }

  private async run(task: () => Promise<void>) {
    if (this.busy) return;
    this.busy = true;
    this.error = this.notice = '';
    try {
      await task();
    } catch (error) {
      if (error instanceof PortalError && error.status === 401 && this.profile) {
        this.resetSession();
      }
      this.notice = '';
      this.error = error instanceof Error ? error.message : 'Unexpected error';
    } finally {
      this.busy = false;
    }
  }

  authenticate() {
    return this.run(async () => {
      const credentials = { username: this.username, password: this.password };
      if (this.register) {
        await request('/auth/register', 'POST', {
          ...credentials, fullName: this.fullName, email: this.email
        });
        this.register = false;
        this.password = '';
        this.notice = 'Account created. Sign in to continue.';
      } else {
        this.profile = await request<Profile>('/auth/portal', 'POST', credentials);
        this.page = 'Overview';
        this.password = '';
        await this.loadWorkspace();
      }
    });
  }

  refresh() {
    return this.run(() => this.loadWorkspace());
  }

  private async loadWorkspace() {
    const profile = this.profile;
    if (!profile) return;
    const list = profile.role === 'ADMIN' ? '/complaints/all'
      : profile.role === 'MANAGER' ? '/management/complaints' : '/complaints/user/' + profile.id;
    this.tickets = await request<Ticket[]>(list);
    if (this.editing && !this.tickets.some(t => t.id === this.editing && t.status === 'Pending')) {
      this.resetDraft();
    }
    if (this.selected) {
      const latest = this.tickets.find(t => t.id === this.selected?.id);
      if (latest) {
        this.selected = latest;
        this.activity = await request('/complaints/' + latest.id + '/activity');
      } else {
        this.closeDetails();
      }
    }
    this.updates = await request('/portal/updates');
    if (profile.role === 'ADMIN') {
      this.feedback = await request('/feedback');
      this.officers = await request('/portal/officers');
    }
  }

  private resetSession() {
    this.profile = null;
    this.tickets = [];
    this.feedback = [];
    this.updates = [];
    this.officers = [];
    this.officer = { username: '', password: '', roleType: '' };
    this.username = this.password = this.fullName = this.email = '';
    this.current = this.next = this.message = this.search = '';
    this.rating = 5;
    this.filter = 'All';
    this.page = 'Overview';
    this.closeDetails();
    this.resetDraft();
  }

  logout() {
    return this.run(async () => {
      await request('/auth/logout', 'POST');
      this.resetSession();
      this.notice = 'Signed out.';
    });
  }

  changePassword() {
    return this.run(async () => {
      await request('/auth/password', 'POST', { current: this.current, next: this.next });
      this.resetSession();
      this.notice = 'Password changed. Sign in again.';
    });
  }

  openActivity(t: Ticket) {
    return this.run(async () => {
      this.activity = await request('/complaints/' + t.id + '/activity');
      this.selected = t;
      this.activityNote = '';
    });
  }

  closeDetails() {
    this.selected = null;
    this.activity = [];
    this.activityNote = '';
  }

  postActivity(status?: Status) {
    return this.run(async () => {
      if (!this.selected || !this.activityNote.trim()) return;
      const path = '/complaints/' + this.selected.id + (status ? '/transition' : '/activity');
      try {
        await request(path, 'POST', { message: this.activityNote, ...(status ? { status } : {}) });
      } catch (error) {
        // Keep the draft note while reconciling a competing status change.
        if (error instanceof PortalError && error.status === 409) await this.loadWorkspace();
        throw error;
      }
      this.activityNote = '';
      await this.loadWorkspace();
      this.notice = 'Update saved.';
    });
  }

  resetDraft() {
    this.editing = 0;
    this.draft = emptyDraft();
  }

  edit(t: Ticket) {
    this.editing = t.id;
    const { description, managementType, departmentType, phoneNumber } = t;
    this.draft = { description, managementType, departmentType, phoneNumber };
  }

  submitTicket() {
    return this.run(async () => {
      const path = '/complaints' + (this.editing ? '/' + this.editing : '') + '?userId=' + this.profile!.id;
      await request(path, this.editing ? 'PUT' : 'POST', this.draft);
      this.resetDraft();
      await this.loadWorkspace();
      this.notice = 'Grievance saved.';
    });
  }

  remove(t: Ticket) {
    if (!confirm('Delete this pending grievance?')) return Promise.resolve();
    return this.run(async () => {
      await request('/complaints/' + t.id + '?userId=' + this.profile!.id, 'DELETE');
      // Clear the deleted ticket even if the follow-up refresh fails.
      this.tickets = this.tickets.filter(ticket => ticket.id !== t.id);
      if (this.selected?.id === t.id) this.closeDetails();
      if (this.editing === t.id) this.resetDraft();
      await this.loadWorkspace();
      this.notice = 'Grievance deleted.';
    });
  }

  addOfficer() {
    return this.run(async () => {
      await request('/management/add', 'POST', this.officer);
      this.officer = { username: '', password: '', roleType: '' };
      await this.loadWorkspace();
      this.notice = 'Officer created.';
    });
  }

  sendFeedback() {
    return this.run(async () => {
      await request('/feedback', 'POST', { message: this.message, rating: this.rating });
      this.message = '';
      this.notice = 'Thank you for your feedback.';
    });
  }

  exportCsv() {
    const escape = (v: unknown) => '"' + String(v).replace(/^[=+@\-\t\r\n]/, "'$&").replace(/"/g, '""') + '"';
    const csv = ['ID,Description,Department,Status',
      ...this.filtered.map(t => [t.id, t.description, t.departmentType, t.status].map(escape).join(','))
    ].join('\n');
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'grievances.csv';
    a.click();
    URL.revokeObjectURL(url);
  }
}
