"use client";

import React, { useCallback, useEffect, useState } from "react";
import { notificationService } from "../services/notificationService";
import type { NotificationItem } from "../types/notification.types";
import { ApiError } from "@/lib/api-client";

export function NotificationsPanel() {
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await notificationService.list();
      setItems(res.content);
      setUnreadCount(res.unreadCount);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to load notifications");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    let es: EventSource | null = null;
    notificationService
      .openSseStream((incoming) => {
        setItems((prev) => [incoming, ...prev]);
        setUnreadCount((c) => c + 1);
      })
      .then((stream) => {
        es = stream;
      })
      .catch(() => {
        // SSE optional when not authenticated or gateway offline
      });
    return () => {
      es?.close();
    };
  }, [load]);

  async function handleMarkRead(id: string) {
    await notificationService.markRead(id);
    await load();
  }

  async function handleMarkAllRead() {
    await notificationService.markAllRead();
    await load();
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-stone-900">Notifications</h1>
          <p className="text-sm text-stone-600">{unreadCount} unread notifications</p>
        </div>
        {unreadCount > 0 && (
          <button
            type="button"
            onClick={handleMarkAllRead}
            className="rounded-lg border border-stone-300 bg-white px-3.5 py-1.5 text-xs font-medium text-stone-800 hover:bg-stone-50"
          >
            Mark all as read
          </button>
        )}
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {loading ? (
        <div className="h-40 animate-pulse rounded-xl bg-stone-100" />
      ) : items.length === 0 ? (
        <div className="rounded-xl border border-dashed border-stone-300 bg-white p-8 text-center text-sm text-stone-600">
          You have no notifications yet.
        </div>
      ) : (
        <div className="space-y-2.5">
          {items.map((n) => (
            <div
              key={n.id}
              className={`flex items-start justify-between gap-4 rounded-xl border p-4 ${
                n.status === "UNREAD"
                  ? "border-teal-200 bg-teal-50/40"
                  : "border-stone-200 bg-white"
              }`}
            >
              <div>
                <div className="text-sm font-semibold text-stone-900">{n.title}</div>
                <p className="mt-0.5 text-sm text-stone-600">{n.message}</p>
                <div className="mt-1.5 font-mono text-xs text-stone-400">
                  {new Date(n.createdAt).toLocaleString()}
                </div>
              </div>
              {n.status === "UNREAD" && (
                <button
                  type="button"
                  onClick={() => handleMarkRead(n.id)}
                  className="shrink-0 rounded-md border border-stone-300 bg-white px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-50"
                >
                  Mark read
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
