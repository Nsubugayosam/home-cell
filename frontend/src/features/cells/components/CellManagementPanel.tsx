"use client";

import React, { useCallback, useEffect, useState } from "react";
import { cellService } from "../services/cellService";
import { createCellSchema } from "../schemas/cell.schema";
import type { CellSummary } from "../types/cell.types";
import { useAuth } from "@/features/auth/hooks/AuthContext";
import { ApiError } from "@/lib/api-client";

export function CellManagementPanel() {
  const { hasAuthority } = useAuth();
  const [cells, setCells] = useState<CellSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [showCreate, setShowCreate] = useState(false);

  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [capacity, setCapacity] = useState("15");
  const [latitude, setLatitude] = useState("0.3476");
  const [longitude, setLongitude] = useState("32.5825");
  const [locationType, setLocationType] = useState<"PRIVATE" | "PUBLIC" | "APPROXIMATE">("PRIVATE");
  const [dayOfWeek, setDayOfWeek] = useState<"SUNDAY" | "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY">("WEDNESDAY");
  const [startTime, setStartTime] = useState("18:00:00");
  const [endTime, setEndTime] = useState("19:30:00");

  const loadCells = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await cellService.list();
      setCells(res.content);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to load cells");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCells();
  }, [loadCells]);

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    const parsed = createCellSchema.safeParse({
      name,
      description: description || undefined,
      capacity: Number(capacity),
      latitude: Number(latitude),
      longitude: Number(longitude),
      locationType,
      dayOfWeek,
      startTime,
      endTime,
    });
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? "Check cell form values");
      return;
    }
    try {
      await cellService.create(parsed.data);
      setName("");
      setDescription("");
      setShowCreate(false);
      await loadCells();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to create cell");
    }
  }

  async function handleToggleStatus(cell: CellSummary) {
    setError(null);
    try {
      if (cell.status === "ACTIVE") {
        await cellService.deactivate(cell.id);
      } else {
        await cellService.activate(cell.id);
      }
      await loadCells();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to update cell status");
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-stone-900">Cell Groups</h1>
          <p className="text-sm text-stone-600">
            Manage cell lifecycle, capacity, meeting schedules, and visibility.
          </p>
        </div>

        {hasAuthority("CELL:CREATE") && (
          <button
            type="button"
            onClick={() => setShowCreate((v) => !v)}
            className="rounded-lg bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800"
          >
            {showCreate ? "Close form" : "New cell"}
          </button>
        )}
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {showCreate && (
        <form
          onSubmit={handleCreate}
          className="grid gap-4 rounded-xl border border-stone-200 bg-white p-5 sm:grid-cols-2"
        >
          <div>
            <label className="block text-xs font-medium text-stone-700">Cell name</label>
            <input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Grace Fellowship Cell"
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Capacity</label>
            <input
              type="number"
              value={capacity}
              onChange={(e) => setCapacity(e.target.value)}
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm"
            />
          </div>
          <div className="sm:col-span-2">
            <label className="block text-xs font-medium text-stone-700">Description</label>
            <input
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Weekly Bible study and fellowship"
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Latitude</label>
            <input
              type="number"
              step="any"
              value={latitude}
              onChange={(e) => setLatitude(e.target.value)}
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 font-mono text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Longitude</label>
            <input
              type="number"
              step="any"
              value={longitude}
              onChange={(e) => setLongitude(e.target.value)}
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 font-mono text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Location visibility</label>
            <select
              value={locationType}
              onChange={(e) => setLocationType(e.target.value as typeof locationType)}
              className="mt-1 w-full rounded-lg border border-stone-300 bg-white px-3 py-2 text-sm"
            >
              <option value="PRIVATE">PRIVATE</option>
              <option value="APPROXIMATE">APPROXIMATE</option>
              <option value="PUBLIC">PUBLIC</option>
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Meeting day</label>
            <select
              value={dayOfWeek}
              onChange={(e) => setDayOfWeek(e.target.value as typeof dayOfWeek)}
              className="mt-1 w-full rounded-lg border border-stone-300 bg-white px-3 py-2 text-sm"
            >
              {["SUNDAY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"].map(
                (d) => (
                  <option key={d} value={d}>
                    {d}
                  </option>
                )
              )}
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">Start time</label>
            <input
              value={startTime}
              onChange={(e) => setStartTime(e.target.value)}
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 font-mono text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-stone-700">End time</label>
            <input
              value={endTime}
              onChange={(e) => setEndTime(e.target.value)}
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 font-mono text-sm"
            />
          </div>
          <div className="sm:col-span-2 flex justify-end">
            <button
              type="submit"
              className="rounded-lg bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800"
            >
              Save cell
            </button>
          </div>
        </form>
      )}

      {loading ? (
        <div className="h-40 animate-pulse rounded-xl bg-stone-100" />
      ) : cells.length === 0 ? (
        <div className="rounded-xl border border-dashed border-stone-300 bg-white p-8 text-center text-sm text-stone-600">
          No cells found.
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-stone-200 bg-white">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-stone-200 bg-stone-50 text-xs font-medium text-stone-600">
              <tr>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Capacity</th>
                <th className="px-4 py-3">Accepting</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-stone-100">
              {cells.map((cell) => (
                <tr key={cell.id} className="hover:bg-stone-50">
                  <td className="px-4 py-3 font-medium text-stone-900">
                    <div>{cell.name}</div>
                    {cell.description && (
                      <div className="text-xs text-stone-500">{cell.description}</div>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <span
                      className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${
                        cell.status === "ACTIVE"
                          ? "bg-teal-50 text-teal-800"
                          : "bg-stone-100 text-stone-700"
                      }`}
                    >
                      {cell.status}
                    </span>
                  </td>
                  <td className="px-4 py-3 font-mono text-xs">{cell.capacity}</td>
                  <td className="px-4 py-3 text-xs">
                    {cell.acceptingMembers ? "Yes" : "No"}
                  </td>
                  <td className="px-4 py-3 text-right">
                    {(hasAuthority("CELL:ACTIVATE") || hasAuthority("CELL:DEACTIVATE")) && (
                      <button
                        type="button"
                        onClick={() => handleToggleStatus(cell)}
                        className="rounded-md border border-stone-300 px-2.5 py-1 text-xs font-medium text-stone-700 hover:bg-stone-100"
                      >
                        {cell.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </button>
                    )}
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
