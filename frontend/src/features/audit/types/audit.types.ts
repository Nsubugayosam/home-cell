export interface AuditEventItem {
  id: string;
  eventId: string;
  eventType: string;
  topic: string;
  producer?: string | null;
  aggregateId?: string | null;
  actorId?: string | null;
  correlationId?: string | null;
  occurredAt?: string | null;
  recordedAt: string;
}
