import { apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common.types";
import type { AuditEventItem } from "../types/audit.types";

export const auditService = {
  search(params?: { eventType?: string; page?: number; size?: number }) {
    const qs = new URLSearchParams();
    if (params?.eventType) qs.set("eventType", params.eventType);
    qs.set("page", String(params?.page ?? 0));
    qs.set("size", String(params?.size ?? 25));
    return apiFetch<PageResponse<AuditEventItem>>(`/api/v1/audit/events?${qs.toString()}`);
  },
};
