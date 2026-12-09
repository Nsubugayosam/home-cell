"use client";

import React, { useEffect, useState } from "react";
import { useCurrentLocation } from "@/features/location/hooks/useCurrentLocation";
import { LocationConsentPanel } from "@/features/location/components/LocationConsentPanel";
import { matchingService } from "../services/matchingService";
import type { MatchingSearchResponse } from "../types/matching.types";
import { CellRecommendationCard } from "./CellRecommendationCard";
import { apiFetch, ApiError } from "@/lib/api-client";

const DAYS = [
  "",
  "SUNDAY",
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
];

export function NearbyCellExplorer() {
  const { status, coordinates, error: locError, requestLocation, setManualCoordinates } =
    useCurrentLocation();
  const [preferredDay, setPreferredDay] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<MatchingSearchResponse | null>(null);
  const [requestingCellId, setRequestingCellId] = useState<string | null>(null);
  const [requestedIds, setRequestedIds] = useState<Set<string>>(new Set());
  const [banner, setBanner] = useState<string | null>(null);

  useEffect(() => {
    if (!coordinates) return;
    let active = true;
    setLoading(true);
    setError(null);
    matchingService
      .search({
        latitude: coordinates.latitude,
        longitude: coordinates.longitude,
        preferredDay: preferredDay || undefined,
      })
      .then((res) => {
        if (active) setResult(res);
      })
      .catch((err) => {
        if (active) {
          setError(
            err instanceof ApiError
              ? err.message
              : "Could not load nearby cell recommendations."
          );
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [coordinates, preferredDay]);

  async function handleRequestJoin(cellId: string) {
    setRequestingCellId(cellId);
    setBanner(null);
    try {
      await apiFetch("/api/v1/membership-requests", {
        method: "POST",
        body: JSON.stringify({ cellId }),
      });
      setRequestedIds((prev) => new Set(prev).add(cellId));
      setBanner("Membership request submitted. You will be notified once it is reviewed.");
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to submit membership request");
    } finally {
      setRequestingCellId(null);
    }
  }

  return (
    <div className="space-y-6">
      <LocationConsentPanel
        status={status}
        coordinates={coordinates}
        error={locError}
        onRequestLocation={requestLocation}
        onManualCoordinates={setManualCoordinates}
      />

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold text-stone-900">Recommended cells</h2>
          {result && (
            <p className="text-xs text-stone-600">
              Searched within {result.searchRadiusKm} km · {result.totalEligible} eligible{" "}
              {result.totalEligible === 1 ? "cell" : "cells"} found (v{result.algorithmVersion})
            </p>
          )}
        </div>

        <div className="flex items-center gap-2">
          <label className="text-xs font-medium text-stone-600">Preferred day</label>
          <select
            value={preferredDay}
            onChange={(e) => setPreferredDay(e.target.value)}
            className="rounded-lg border border-stone-300 bg-white px-3 py-1.5 text-xs text-stone-900"
          >
            <option value="">Any day</option>
            {DAYS.filter(Boolean).map((d) => (
              <option key={d} value={d}>
                {d}
              </option>
            ))}
          </select>
        </div>
      </div>

      {banner && (
        <div className="rounded-lg border border-teal-200 bg-teal-50 px-4 py-2.5 text-sm text-teal-900">
          {banner}
        </div>
      )}

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {loading && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((n) => (
            <div key={n} className="h-48 animate-pulse rounded-xl border border-stone-200 bg-stone-100" />
          ))}
        </div>
      )}

      {!loading && result && result.recommendations.length === 0 && (
        <div className="rounded-xl border border-dashed border-stone-300 bg-white p-8 text-center">
          <p className="text-sm font-medium text-stone-800">
            No eligible cells found within {result.searchRadiusKm} km.
          </p>
          <p className="mt-1 text-xs text-stone-500">
            Try clearing your preferred day filter or adjusting your search coordinates.
          </p>
        </div>
      )}

      {!loading && result && result.recommendations.length > 0 && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {result.recommendations.map((cell) => (
            <CellRecommendationCard
              key={cell.cellId}
              cell={cell}
              requesting={requestingCellId === cell.cellId}
              requested={requestedIds.has(cell.cellId)}
              onRequestJoin={handleRequestJoin}
            />
          ))}
        </div>
      )}
    </div>
  );
}
