"use client";

import React, { useCallback, useEffect, useState } from "react";
import { adminService } from "../services/adminService";
import type { PermissionItem, RoleItem, SessionItem } from "../types/admin.types";
import { useAuth } from "@/features/auth/hooks/AuthContext";
import { ApiError } from "@/lib/api-client";

export function AdministrationPanel() {
  const { hasAuthority } = useAuth();
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [permissions, setPermissions] = useState<PermissionItem[]>([]);
  const [sessions, setSessions] = useState<SessionItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [r, p, s] = await Promise.all([
        hasAuthority("ROLE:VIEW") ? adminService.listRoles() : Promise.resolve([]),
        hasAuthority("PERMISSION:VIEW") ? adminService.listPermissions() : Promise.resolve([]),
        adminService.listMySessions().catch(() => []),
      ]);
      setRoles(r);
      setPermissions(p);
      setSessions(s);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to load administration data");
    } finally {
      setLoading(false);
    }
  }, [hasAuthority]);

  useEffect(() => {
    load();
  }, [load]);

  async function handleRevokeSession(id: string) {
    await adminService.revokeSession(id);
    await load();
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-xl font-semibold text-stone-900">Administration & RBAC</h1>
        <p className="text-sm text-stone-600">
          Platform roles, permission catalog, and active authentication sessions.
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
          {roles.length > 0 && (
            <section className="space-y-3">
              <h2 className="text-base font-semibold text-stone-900">Roles</h2>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {roles.map((r) => (
                  <div key={r.id} className="rounded-xl border border-stone-200 bg-white p-4">
                    <div className="font-mono text-sm font-semibold text-stone-900">
                      {r.roleName}
                    </div>
                    {r.description && (
                      <p className="mt-1 text-xs text-stone-600">{r.description}</p>
                    )}
                  </div>
                ))}
              </div>
            </section>
          )}

          {permissions.length > 0 && (
            <section className="space-y-3">
              <h2 className="text-base font-semibold text-stone-900">
                Permission Catalog ({permissions.length})
              </h2>
              <div className="flex flex-wrap gap-2 rounded-xl border border-stone-200 bg-white p-4">
                {permissions.map((p) => (
                  <span
                    key={p.id}
                    title={p.description ?? undefined}
                    className="rounded-md bg-stone-100 px-2.5 py-1 font-mono text-xs text-stone-800"
                  >
                    {p.resource}:{p.action}
                  </span>
                ))}
              </div>
            </section>
          )}

          <section className="space-y-3">
            <h2 className="text-base font-semibold text-stone-900">My Active Sessions</h2>
            {sessions.length === 0 ? (
              <div className="rounded-xl border border-dashed border-stone-300 bg-white p-6 text-sm text-stone-600">
                No active sessions returned.
              </div>
            ) : (
              <div className="overflow-hidden rounded-xl border border-stone-200 bg-white">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-stone-200 bg-stone-50 text-xs font-medium text-stone-600">
                    <tr>
                      <th className="px-4 py-3">IP Address</th>
                      <th className="px-4 py-3">Issued</th>
                      <th className="px-4 py-3">Expires</th>
                      <th className="px-4 py-3 text-right">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-stone-100">
                    {sessions.map((s) => (
                      <tr key={s.id}>
                        <td className="px-4 py-3 font-mono text-xs">{s.ipAddress ?? "—"}</td>
                        <td className="px-4 py-3 font-mono text-xs">
                          {new Date(s.issuedAt).toLocaleString()}
                        </td>
                        <td className="px-4 py-3 font-mono text-xs">
                          {new Date(s.expiresAt).toLocaleString()}
                        </td>
                        <td className="px-4 py-3 text-right">
                          <button
                            type="button"
                            onClick={() => handleRevokeSession(s.id)}
                            className="rounded-md border border-stone-300 px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-100"
                          >
                            Revoke
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
