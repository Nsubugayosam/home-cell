"use client";

import React, { useEffect, useState } from "react";
import { auditService } from "../services/auditService";
import type { AuditEventItem } from "../types/audit.types";
import { ApiError } from "@/lib/api-client";

export function AuditTrailPanel() {
  const [events, setEvents] = useState<AuditEventItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    auditService
      .search()
      .then((res) => setEvents(res.content))
      .catch((err) =>
        setError(err instanceof ApiError ? err.message : "Failed to load audit events")
      )
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-semibold text-stone-900">Compliance Audit Trail</h1>
        <p className="text-sm text-stone-600">
          Immutable log of domain events recorded across identity, cell, and membership topics.
        </p>
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {loading ? (
        <div className="h-40 animate-pulse rounded-xl bg-stone-100" />
      ) : events.length === 0 ? (
        <div className="rounded-xl border border-dashed border-stone-300 bg-white p-8 text-center text-sm text-stone-600">
          No audit events recorded yet.
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-stone-200 bg-white">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-stone-200 bg-stone-50 text-xs font-medium text-stone-600">
              <tr>
                <th className="px-4 py-3">Event Type</th>
                <th className="px-4 py-3">Producer</th>
                <th className="px-4 py-3">Aggregate</th>
                <th className="px-4 py-3">Recorded</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-stone-100">
              {events.map((e) => (
                <tr key={e.id}>
                  <td className="px-4 py-3 font-medium text-stone-900">{e.eventType}</td>
                  <td className="px-4 py-3 font-mono text-xs text-stone-600">{e.producer ?? "—"}</td>
                  <td className="px-4 py-3 font-mono text-xs text-stone-600">{e.aggregateId ?? "—"}</td>
                  <td className="px-4 py-3 font-mono text-xs text-stone-500">
                    {new Date(e.recordedAt).toLocaleString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
