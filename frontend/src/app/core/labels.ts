import { Category, Channel, JobStatus, JobTrigger, Priority, Role, TicketStatus, Tier } from './models';

export const STATUS_LABEL: Record<TicketStatus, string> = {
  NEW: 'New',
  OPEN: 'Open',
  PENDING: 'Pending',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
};

export const PRIORITY_LABEL: Record<Priority, string> = {
  URGENT: 'Urgent',
  HIGH: 'High',
  MEDIUM: 'Medium',
  LOW: 'Low',
};

/** Hours allowed to resolve a ticket; mirrors the backend Priority enum. */
export const PRIORITY_TARGET_HOURS: Record<Priority, number> = {
  URGENT: 4,
  HIGH: 24,
  MEDIUM: 72,
  LOW: 120,
};

export const CATEGORY_LABEL: Record<Category, string> = {
  ACCESS: 'Access & login',
  BUG: 'Bug',
  QUESTION: 'How-to question',
  INTEGRATION: 'Integrations',
  FEATURE_REQUEST: 'Feature request',
};

export const CHANNEL_LABEL: Record<Channel, string> = {
  EMAIL: 'Email',
  PORTAL: 'Portal',
  PHONE: 'Phone',
  CHAT: 'Chat',
};

export const TIER_LABEL: Record<Tier, string> = {
  STARTER: 'Starter plan',
  GROWTH: 'Growth plan',
  ENTERPRISE: 'Enterprise plan',
};

export const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Support lead',
  AGENT: 'Agent',
};

export const TRIGGER_LABEL: Record<JobTrigger, string> = {
  SCHEDULE: 'Scheduled',
  MANUAL: 'Run by hand',
  STARTUP: 'On startup',
};

export function options<K extends string>(labels: Record<K, string>): { label: string; value: K }[] {
  return (Object.keys(labels) as K[]).map((value) => ({ label: labels[value], value }));
}

export const RESULT_LABEL: Record<JobStatus, string> = {
  RUNNING: 'Running',
  SUCCEEDED: 'Succeeded',
  FAILED: 'Failed',
  SKIPPED: 'Skipped',
};
