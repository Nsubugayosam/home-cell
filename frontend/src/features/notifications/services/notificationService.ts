import { API_BASE_URL, apiFetch } from "@/lib/api-client";
import type { NotificationItem, NotificationPage } from "../types/notification.types";

export const notificationService = {
  list(page = 0, size = 20) {
    return apiFetch<NotificationPage>(`/api/v1/notifications?page=${page}&size=${size}`);
  },

  markRead(id: string) {
    return apiFetch<NotificationItem>(`/api/v1/notifications/${id}/read`, { method: "POST" });
  },

  markAllRead() {
    return apiFetch<{ updated: number }>("/api/v1/notifications/read-all", { method: "POST" });
  },

  async openSseStream(onMessage: (item: NotificationItem) => void): Promise<EventSource> {
    const { ticket } = await apiFetch<{ ticket: string }>("/api/v1/gateway/sse-ticket", {
      method: "POST",
    });
    const es = new EventSource(
      `${API_BASE_URL}/api/v1/notifications/sse/stream?ticket=${encodeURIComponent(ticket)}`
    );
    es.addEventListener("notification", (ev) => {
      try {
        onMessage(JSON.parse((ev as MessageEvent).data) as NotificationItem);
      } catch {
        // ignore malformed event
      }
    });
    return es;
  },
};
