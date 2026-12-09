import { apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common.types";
import type { CreateCellInput } from "../schemas/cell.schema";
import type { CellDetail, CellSummary } from "../types/cell.types";

export const cellService = {
  getById(id: string) {
    return apiFetch<CellDetail>(`/api/v1/cells/${id}`);
  },
  list(params?: { query?: string; status?: string; page?: number; size?: number }) {
    const qs = new URLSearchParams();
    if (params?.query) qs.set("query", params.query);
    if (params?.status) qs.set("status", params.status);
    qs.set("page", String(params?.page ?? 0));
    qs.set("size", String(params?.size ?? 20));
    return apiFetch<PageResponse<CellSummary>>(`/api/v1/cells?${qs.toString()}`);
  },

  create(input: CreateCellInput) {
    return apiFetch<CellSummary>("/api/v1/cells", {
      method: "POST",
      body: JSON.stringify({
        name: input.name,
        description: input.description,
        capacity: input.capacity,
        location: {
          latitude: input.latitude,
          longitude: input.longitude,
          locationType: input.locationType,
        },
        schedule: {
          dayOfWeek: input.dayOfWeek,
          startTime: input.startTime,
          endTime: input.endTime,
          frequency: "WEEKLY",
          timezone: "UTC",
        },
      }),
    });
  },

  activate(id: string) {
    return apiFetch<CellSummary>(`/api/v1/cells/${id}/activate`, { method: "POST" });
  },

  deactivate(id: string) {
    return apiFetch<CellSummary>(`/api/v1/cells/${id}/deactivate`, { method: "POST" });
  },
};
