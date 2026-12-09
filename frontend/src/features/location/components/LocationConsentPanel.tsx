"use client";

import React, { useState } from "react";
import { Compass, MapPin, ShieldCheck } from "lucide-react";
import type { Coordinates, LocationStatus } from "../types/location.types";

interface Props {
  status: LocationStatus;
  coordinates: Coordinates | null;
  error: string | null;
  onRequestLocation: () => void;
  onManualCoordinates: (lat: number, lng: number) => void;
}

export function LocationConsentPanel({
  status,
  coordinates,
  error,
  onRequestLocation,
  onManualCoordinates,
}: Props) {
  const [manualLat, setManualLat] = useState("0.3476");
  const [manualLng, setManualLng] = useState("32.5825");

  function handleManualSubmit(e: React.FormEvent) {
    e.preventDefault();
    const lat = Number(manualLat);
    const lng = Number(manualLng);
    if (!Number.isNaN(lat) && !Number.isNaN(lng)) {
      onManualCoordinates(lat, lng);
    }
  }

  return (
    <div className="rounded-xl border border-stone-200 bg-white p-5">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-3">
          <div className="rounded-lg bg-teal-50 p-2.5 text-teal-700">
            <Compass className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-semibold text-stone-900">
              Share your location to find nearby cells
            </h2>
            <p className="mt-0.5 flex items-center gap-1.5 text-xs text-stone-600">
              <ShieldCheck className="h-3.5 w-3.5 text-teal-700" />
              Used only for this search — never stored or tracked continuously.
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={onRequestLocation}
          disabled={status === "requesting"}
          className="inline-flex items-center justify-center gap-2 rounded-lg bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800 disabled:opacity-60"
        >
          <MapPin className="h-4 w-4" />
          {status === "requesting" ? "Locating..." : "Use my current location"}
        </button>
      </div>

      {coordinates && (
        <p className="mt-3 text-xs font-mono text-stone-600">
          Search origin: {coordinates.latitude.toFixed(4)}, {coordinates.longitude.toFixed(4)}
          {coordinates.accuracyMeters ? ` (±${coordinates.accuracyMeters}m)` : ""}
        </p>
      )}

      {error && (
        <div className="mt-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
          {error}
        </div>
      )}

      <form
        onSubmit={handleManualSubmit}
        className="mt-4 flex flex-wrap items-end gap-3 border-t border-stone-100 pt-3"
      >
        <div>
          <label className="block text-xs font-medium text-stone-600">Latitude</label>
          <input
            type="number"
            step="any"
            value={manualLat}
            onChange={(e) => setManualLat(e.target.value)}
            className="mt-1 w-32 rounded-md border border-stone-300 px-2.5 py-1.5 font-mono text-xs text-stone-900"
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-stone-600">Longitude</label>
          <input
            type="number"
            step="any"
            value={manualLng}
            onChange={(e) => setManualLng(e.target.value)}
            className="mt-1 w-32 rounded-md border border-stone-300 px-2.5 py-1.5 font-mono text-xs text-stone-900"
          />
        </div>
        <button
          type="submit"
          className="rounded-md border border-stone-300 bg-stone-50 px-3 py-1.5 text-xs font-medium text-stone-800 hover:bg-stone-100"
        >
          Search with coordinates
        </button>
      </form>
    </div>
  );
}
