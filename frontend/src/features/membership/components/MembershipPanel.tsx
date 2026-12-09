"use client";

import React, { useCallback, useEffect, useState } from "react";
import { membershipService } from "../services/membershipService";
import type { MembershipItem, MembershipRequestItem } from "../types/membership.types";
import { useAuth } from "@/features/auth/hooks/AuthContext";
import { ApiError } from "@/lib/api-client";

export function MembershipPanel() {
  const { hasAuthority } = useAuth();
  const [requests, setRequests] = useState<MembershipRequestItem[]>([]);
  const [memberships, setMemberships] = useState<MembershipItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [transferId, setTransferId] = useState<string | null>(null);
  const [targetCellId, setTargetCellId] = useState("");
  const [transferReason, setTransferReason] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [reqPage, memPage] = await Promise.all([
        membershipService.listRequests(),
        membershipService.listMemberships(),
      ]);
      setRequests(reqPage.content);
      setMemberships(memPage.content);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to load membership data");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  async function handleAction(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      await load();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Operation failed");
    }
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-xl font-semibold text-stone-900">Memberships & Requests</h1>
        <p className="text-sm text-stone-600">
          Track pending cell join requests, approvals, and active memberships.
        </p>
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {loading ? (
        <div className="h-40 animate-pulse rounded-xl bg-stone-100" />
      ) : (
        <>
          <section className="space-y-3">
            <h2 className="text-base font-semibold text-stone-900">Membership Requests</h2>
            {requests.length === 0 ? (
              <div className="rounded-xl border border-dashed border-stone-300 bg-white p-6 text-sm text-stone-600">
                No membership requests found.
              </div>
            ) : (
              <div className="overflow-hidden rounded-xl border border-stone-200 bg-white">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-stone-200 bg-stone-50 text-xs font-medium text-stone-600">
                    <tr>
                      <th className="px-4 py-3">Cell ID</th>
                      <th className="px-4 py-3">User ID</th>
                      <th className="px-4 py-3">Status</th>
                      <th className="px-4 py-3 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-stone-100">
                    {requests.map((r) => (
                      <tr key={r.id}>
                        <td className="px-4 py-3 font-mono text-xs">{r.cellId}</td>
                        <td className="px-4 py-3 font-mono text-xs">{r.userId}</td>
                        <td className="px-4 py-3">
                          <span className="rounded-full bg-stone-100 px-2 py-0.5 text-xs font-medium text-stone-800">
                            {r.status}
                          </span>
                        </td>
                        <td className="px-4 py-3 text-right space-x-2">
                          {r.status === "PENDING" && hasAuthority("MEMBERSHIP:APPROVE") && (
                            <button
                              type="button"
                              onClick={() => handleAction(() => membershipService.approveRequest(r.id))}
                              className="rounded-md bg-teal-700 px-2.5 py-1 text-xs font-medium text-white hover:bg-teal-800"
                            >
                              Approve
                            </button>
                          )}
                          {r.status === "PENDING" && hasAuthority("MEMBERSHIP:REJECT") && (
                            <button
                              type="button"
                              onClick={() => handleAction(() => membershipService.rejectRequest(r.id))}
                              className="rounded-md border border-stone-300 px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-100"
                            >
                              Reject
                            </button>
                          )}
                          {r.status === "PENDING" && (
                            <button
                              type="button"
                              onClick={() => handleAction(() => membershipService.cancelRequest(r.id))}
                              className="rounded-md border border-stone-300 px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-100"
                            >
                              Cancel
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="space-y-3">
            <h2 className="text-base font-semibold text-stone-900">Memberships</h2>
            {memberships.length === 0 ? (
              <div className="rounded-xl border border-dashed border-stone-300 bg-white p-6 text-sm text-stone-600">
                No membership records yet.
              </div>
            ) : (
              <div className="overflow-hidden rounded-xl border border-stone-200 bg-white">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-stone-200 bg-stone-50 text-xs font-medium text-stone-600">
                    <tr>
                      <th className="px-4 py-3">Cell ID</th>
                      <th className="px-4 py-3">Status</th>
                      <th className="px-4 py-3">Joined</th>
                      <th className="px-4 py-3 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-stone-100">
                    {memberships.map((m) => (
                      <tr key={m.id}>
                        <td className="px-4 py-3 font-mono text-xs">{m.cellId}</td>
                        <td className="px-4 py-3">
                          <span
                            className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                              m.status === "ACTIVE"
                                ? "bg-teal-50 text-teal-800"
                                : "bg-stone-100 text-stone-700"
                            }`}
                          >
                            {m.status}
                          </span>
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-stone-600">
                          {new Date(m.joinedAt).toLocaleDateString()}
                        </td>
                        <td className="px-4 py-3 text-right space-x-2">
                          {m.status === "ACTIVE" && hasAuthority("MEMBERSHIP:TRANSFER") && (
                            <button
                              type="button"
                              onClick={() => {
                                setTransferId(m.id);
                                setTargetCellId("");
                                setTransferReason("");
                              }}
                              className="rounded-md border border-teal-700 px-2.5 py-1 text-xs font-medium text-teal-800 hover:bg-teal-50"
                            >
                              Transfer
                            </button>
                          )}
                          {m.status === "ACTIVE" && (
                            <button
                              type="button"
                              onClick={() => handleAction(() => membershipService.endMembership(m.id))}
                              className="rounded-md border border-stone-300 px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-100"
                            >
                              Leave / End
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {transferId && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!targetCellId.trim()) return;
                handleAction(async () => {
                  await membershipService.transferMembership(
                    transferId,
                    targetCellId.trim(),
                    transferReason.trim() || undefined
                  );
                  setTransferId(null);
                });
              }}
              className="rounded-xl border border-teal-200 bg-teal-50/40 p-5 space-y-3"
            >
              <h3 className="text-sm font-semibold text-stone-900">
                Transfer Membership ({transferId})
              </h3>
              <div className="grid gap-3 sm:grid-cols-2">
                <div>
                  <label className="block text-xs font-medium text-stone-700">
                    Target Cell ID (UUID)
                  </label>
                  <input
                    required
                    value={targetCellId}
                    onChange={(e) => setTargetCellId(e.target.value)}
                    placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                    className="mt-1 w-full rounded-lg border border-stone-300 bg-white px-3 py-2 font-mono text-xs"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-stone-700">Reason</label>
                  <input
                    value={transferReason}
                    onChange={(e) => setTransferReason(e.target.value)}
                    placeholder="Member relocated"
                    className="mt-1 w-full rounded-lg border border-stone-300 bg-white px-3 py-2 text-xs"
                  />
                </div>
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setTransferId(null)}
                  className="rounded-lg border border-stone-300 bg-white px-3 py-1.5 text-xs font-medium text-stone-700"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="rounded-lg bg-teal-700 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-teal-800"
                >
                  Confirm transfer
                </button>
              </div>
            </form>
          )}
        </>
      )}
    </div>
  );
}
