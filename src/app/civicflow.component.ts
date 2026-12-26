import { ChangeDetectionStrategy, Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PortalError, request } from './portal-api';

interface LogEntry {
  id: number;
  officer: string;
  department: string;
  action: string;
  ticketId: number | null;
  occurredAt: string;
}

interface Profile {
  id: number;
  username: string;
  role: 'USER' | 'MANAGER' | 'ADMIN';
  roleType: string;
}

const STATUSES = ['Pending', 'In progress', 'Resolved', 'Closed'] as const;
type Status = typeof STATUSES[number];
type Filter = Status | 'All';

interface Officer { username: string; roleType: string; senior?: boolean }

interface Ticket {
  assignee?: string | null;
  startedAt?: string;
  dueAt?: string;
  resolvedAt?: string;
  resolvedBy?: string;
  escalation?: number;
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
  officers: Officer[] = [];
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

  readonly icons: Record<string,string> = {
  "Performance": "M3 4v16h18M6 15l5-6 4 3 6-8M16 4h5v5",
  "Overview": "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
  "Grievances": "M4 4h16v13H9l-5 4z M8 9h8 M8 13h5",
  "Updates": "M3 12h4l3-8 4 16 3-8h4",
  "Analytics": "M4 3v18h17 M9 16v-5 M14 16V5 M19 16V9",
  "Officers": "M15 21v-3a6 6 0 0 0-12 0v3 M13 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0 M17 5a3 3 0 0 1 0 6 M18 14q4 1 3 7",
  "Feedback": "M12 2l3 7 7 .5-5.5 5 1.5 7-6-4-6 4 1.5-7-5.5-5L9 9z",
  "Settings": "M3 7h5m5 0h8M3 17h10m5 0h3M8 4h5v6H8zM13 14h5v6h-5z",
  "Officer log": "M5 3h14v18H5z M9 8h6 M9 12h6 M9 16h3",
  "exit": "M10 3H4v18h6 M10 12h11m-4-4 4 4-4 4",
  "refresh": "M20 10a8 8 0 1 0-1 7 M20 4v6h-6",
  "download": "M12 3v12m-5-5 5 5 5-5 M4 16v5h16v-5",
  "moon": "M20 15A9 9 0 0 1 9 3a9 9 0 1 0 11 12z",
  "edit": "M4 20l5-1L21 7l-4-4L5 15z M14 6l4 4",
  "delete": "M4 6h16M7 6l1 15h8l1-15M10 3h4 M11 10v7m3-7v7",
  "details": "M2 12q10-15 20 0-10 15-20 0M15 12a3 3 0 1 0-6 0 3 3 0 1 0 6 0",
  "plus": "M12 4v16M4 12h16",
  "Pending": "M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 7v5l3 2",
  "In progress": "M12 3a9 9 0 1 1-9 9M12 3v9H3",
  "Resolved": "M4 12l5 5L20 6",
  "Closed": "M5 10h14v11H5zM8 10V7a4 4 0 0 1 8 0v3",
  "All": "M4 4h16v13H9l-5 4z M8 9h8 M8 13h5"
};
  departments: string[] = [];
  audit: LogEntry[] = [];
  auditQuery = '';
  moreLogs = false;

  get visibleLogs() {
    const q = this.auditQuery.trim().toLowerCase();
    return this.audit.filter(e =>
      [e.officer, e.department, e.action, e.ticketId ? 'GRV-' + e.ticketId : '']
        .join(' ').toLowerCase().includes(q));
  }

  private async readLog(before?: number) {
    if (this.profile?.role !== 'ADMIN') return;
    const rows = await request<LogEntry[]>('/admin/officer-log' + (before ? '?before=' + before : ''));
    this.audit = before ? this.audit.concat(rows) : rows;
    this.moreLogs = rows.length === 100;
  }

  loadOlder() {
    return this.run(() => this.readLog(this.audit[this.audit.length - 1]?.id));
  }

  async navigate(page: string) {
    if (this.busy || this.page === page || !this.pages.includes(page)) return;
    this.page = page;
    await this.run(async () => {
      if (page === 'Officer log') await this.readLog();
      if (this.profile?.role === 'MANAGER') await request('/management/events','POST',{event:page});
    });
  }

  get pages() {
    const extra = this.profile?.role === 'ADMIN' ? ['Officers', 'Performance', 'Officer log', 'Feedback']
      : this.profile?.role === 'USER' ? ['Feedback'] : [];
    return ['Overview', 'Grievances', 'Updates', 'Analytics', ...extra, 'Settings'];
  }

  active(t: Ticket) {
    return t.status === 'Pending' || t.status === 'In progress';
  }

  canWork(t: Ticket) {
    return this.profile?.role !== 'MANAGER' || (t.departmentType === this.profile.roleType &&
      (!t.assignee || t.assignee === this.profile.username));
  }

  late(t: Ticket) {
    return !!t.dueAt && this.active(t) && Date.parse(t.dueAt) <= Date.now();
  }

  deadline(t: Ticket) {
    if (!t.dueAt) return '';
    if (!this.active(t)) return !t.resolvedAt ? '' :
      Date.parse(t.resolvedAt) <= Date.parse(t.dueAt) ? 'Met SLA' : 'Resolved late';
    if (t.escalation === 2) return 'Admin review';
    if (t.escalation === 1) return 'Senior review';
    return this.late(t) ? 'Overdue' : Math.ceil((Date.parse(t.dueAt)-Date.now())/3600000) + 'h left';
  }

  get reviewQueue() {
    return this.tickets.filter(t => this.active(t) && (t.escalation || !t.assignee || this.late(t)));
  }

  get performance() {
    return this.officers.map(o => {
      const open = this.tickets.filter(t => this.active(t) && t.assignee === o.username);
      const done = this.tickets.filter(t => !this.active(t) && t.resolvedBy === o.username &&
        t.startedAt && t.resolvedAt && t.dueAt);
      const onTime = done.filter(t => Date.parse(t.resolvedAt!) <= Date.parse(t.dueAt!)).length;
      const elapsed = done.reduce((n,t) => n + Date.parse(t.resolvedAt!) - Date.parse(t.startedAt!), 0);
      return { ...o, open: open.length, late: open.filter(t => this.late(t)).length,
        resolved: done.length, hours: done.length ? (elapsed / done.length / 3600000).toFixed(1) : null,
        met: done.length ? Math.round(100 * onTime / done.length) : null };
    });
  }

  eligible(t: Ticket) {
    return this.officers.filter(o => o.roleType === t.departmentType);
  }

  assign(t: Ticket, username: string) {
    return this.run(async () => {
      await request('/admin/assign/' + t.id, 'POST', {username});
      await this.loadWorkspace();
      this.notice = 'Assigned to ' + username + '. Deadline unchanged.';
    });
  }

  toggleSenior(o: Officer) {
    return this.run(async () => {
      await request('/admin/senior', 'POST', {username:o.username, senior:String(!o.senior)});
      await this.loadWorkspace();
      this.notice = 'Officer role updated.';
    });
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
      ('GRV-' + t.id + ' ' + t.description + ' ' + t.departmentType + ' ' + (t.assignee || '')).toLowerCase().includes(query));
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
    if (profile.role !== 'MANAGER') this.departments = await request<string[]>('/portal/departments');
    if (profile.role === 'ADMIN') {
      if (this.page === 'Officer log') await this.readLog();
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
    this.departments = [];
    this.audit = [];
    this.moreLogs = false;
    this.auditQuery = '';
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

  async exportCsv() {
    if (this.profile?.role === 'MANAGER') {
      try { await request('/management/events','POST',{ event:'CSV export' }); }
      catch { this.error = 'Export could not be recorded. Please retry.'; return; }
    }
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
