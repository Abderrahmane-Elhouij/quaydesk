// Shapes returned by the Quaydesk API. Kept in one place so the contract is easy to review.

export type Role = 'ADMIN' | 'AGENT';
export type TicketStatus = 'NEW' | 'OPEN' | 'PENDING' | 'RESOLVED' | 'CLOSED';
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';
export type Category = 'ACCESS' | 'BUG' | 'QUESTION' | 'INTEGRATION' | 'FEATURE_REQUEST';
export type Channel = 'EMAIL' | 'PORTAL' | 'PHONE' | 'CHAT';
export type SlaState = 'ON_TRACK' | 'AT_RISK' | 'BREACHED' | 'MET';
export type Tier = 'STARTER' | 'GROWTH' | 'ENTERPRISE';
export type ActivityType = 'CREATED' | 'IMPORTED' | 'COMMENT' | 'STATUS' | 'PRIORITY' | 'ASSIGNMENT' | 'SLA' | 'SYSTEM';

export interface Profile {
  id: number;
  email: string;
  fullName: string;
  role: Role;
}

export interface LoginResponse {
  token: string;
  expiresAt: string;
  user: Profile;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface UserRef {
  id: number;
  name: string;
}

export interface CustomerRef {
  id: number;
  name: string;
  tier: Tier;
}

export interface TicketSummary {
  id: number;
  reference: string;
  subject: string;
  customer: CustomerRef;
  status: TicketStatus;
  priority: Priority;
  category: Category;
  channel: Channel;
  assignee?: UserRef;
  createdAt: string;
  updatedAt: string;
  dueAt: string;
  resolvedAt?: string;
  slaState: SlaState;
}

export interface Permissions {
  canEdit: boolean;
  canComment: boolean;
  canClaim: boolean;
  canRelease: boolean;
  canReassign: boolean;
}

export interface Activity {
  id: number;
  type: ActivityType;
  message: string;
  author?: UserRef;
  createdAt: string;
}

export interface TicketDetail extends Omit<TicketSummary, 'customer'> {
  description?: string;
  customer: CustomerRef;
  customerEmail: string;
  breachedAt?: string;
  nextStatuses: TicketStatus[];
  permissions: Permissions;
  activity: Activity[];
}

export interface TicketQuery {
  q?: string;
  status?: TicketStatus[];
  priority?: Priority[];
  category?: Category[];
  assigneeId?: number;
  unassigned?: boolean;
  customerId?: number;
  due?: 'OVERDUE' | 'AT_RISK';
  createdFrom?: string;
  createdTo?: string;
  page: number;
  size: number;
  sort: string;
}

export interface NewTicket {
  subject: string;
  description?: string;
  customerId: number;
  priority: Priority;
  category: Category;
  channel: Channel;
  assigneeId?: number;
}

export interface CustomerOption {
  id: number;
  name: string;
  tier: Tier;
}

export interface DirectoryEntry {
  id: number;
  fullName: string;
  role: Role;
  active: boolean;
}

export interface TeamMember {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  createdAt: string;
  openTickets: number;
  /** One of the shared sign-ins of the public demo: role and status cannot be changed. */
  protectedAccount: boolean;
}

export interface InstanceInfo {
  publicDemo: boolean;
  resetsOnRestart: boolean;
  resetsOnSchedule: boolean;
}

export interface DayStats {
  day: string;
  created: number;
  resolved: number;
  breached: number;
  backlog: number;
  avgResolutionMinutes?: number;
}

export interface ResolutionWindow {
  resolved: number;
  slaCompliancePct?: number;
  medianResolutionHours?: number;
}

export interface Dashboard {
  kpis: {
    openTickets: number;
    unassigned: number;
    breachedOpen: number;
    atRisk: number;
    myOpen: number;
    last30Days: ResolutionWindow;
    previous30Days: ResolutionWindow;
  };
  trend: DayStats[];
  openByPriority: { key: Priority; count: number }[];
  openByCategory: { key: Category; count: number }[];
  workload: { id: number; name: string; open: number; breached: number; resolved7d: number }[];
  dueSoonest: {
    id: number;
    reference: string;
    subject: string;
    customer: string;
    priority: Priority;
    createdAt: string;
    dueAt: string;
    assignee?: string;
    slaState: SlaState;
  }[];
  generatedAt: string;
}

export interface ImportReport {
  fileName: string;
  totalRows: number;
  validRows: number;
  invalidRows: number;
  errors: { row: number; column: string; value: string; message: string }[];
  errorsTruncated: boolean;
  preview: { row: number; subject: string; customer: string; priority: Priority; category: Category; assignee?: string }[];
  imported?: number;
}

export type JobTrigger = 'SCHEDULE' | 'MANUAL' | 'STARTUP';
export type JobStatus = 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'SKIPPED';

export interface JobRun {
  id: number;
  job: string;
  trigger: JobTrigger;
  triggeredBy?: string;
  status: JobStatus;
  startedAt: string;
  finishedAt?: string;
  durationMs?: number;
  processed: number;
  message?: string;
}

export interface Job {
  name: string;
  title: string;
  description: string;
  cron: string;
  nextRunAt?: string;
  lastRun?: JobRun;
}

/** RFC 9457 problem document, as sent by the API for every error. */
export interface Problem {
  title?: string;
  detail?: string;
  status?: number;
  fields?: Record<string, string>;
}
