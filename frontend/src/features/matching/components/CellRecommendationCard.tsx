"use client";

import React from "react";
import { Calendar, Clock, MapPin, Users } from "lucide-react";
import type { CellRecommendation } from "../types/matching.types";

interface Props {
  cell: CellRecommendation;
  requesting: boolean;
  requested: boolean;
  onRequestJoin: (cellId: string) => void;
}

function formatDistance(meters: number, km: number): string {
  if (meters < 1000) return `${meters} m away`;
  return `${km.toFixed(1)} km away`;
}

export function CellRecommendationCard({
  cell,
  requesting,
  requested,
  onRequestJoin,
}: Props) {
  return (
    <div className="flex flex-col justify-between rounded-xl border border-stone-200 bg-white p-5 transition-colors hover:border-stone-300">
      <div>
        <div className="flex items-start justify-between gap-3">
          <h3 className="text-base font-semibold text-stone-900">{cell.cellName}</h3>
          <span className="shrink-0 rounded-full bg-teal-50 px-2.5 py-0.5 font-mono text-xs font-medium text-teal-800">
            {formatDistance(cell.distanceMeters, cell.distanceKm)}
          </span>
        </div>

        <div className="mt-3 space-y-1.5 text-sm text-stone-600">
          {cell.meetingDay && (
            <div className="flex items-center gap-2">
              <Calendar className="h-4 w-4 text-stone-400" />
              <span>{cell.meetingDay}</span>
              {cell.meetingStartTime && (
                <>
                  <Clock className="ml-2 h-4 w-4 text-stone-400" />
                  <span className="font-mono text-xs">
                    {cell.meetingStartTime.slice(0, 5)}
                    {cell.meetingEndTime ? ` – ${cell.meetingEndTime.slice(0, 5)}` : ""}
                  </span>
                </>
              )}
            </div>
          )}

          <div className="flex items-center gap-2">
            <Users className="h-4 w-4 text-stone-400" />
            <span>
              {cell.availableSpots} of {cell.capacity} spots open
            </span>
          </div>

          <div className="flex items-center gap-2">
            <MapPin className="h-4 w-4 text-stone-400" />
            <span>
              {cell.locationType === "PUBLIC"
                ? "Public meeting venue"
                : "Private home — exact address shared after approval"}
            </span>
          </div>
        </div>
      </div>

      <div className="mt-5 flex items-center justify-between border-t border-stone-100 pt-4">
        <span className="font-mono text-xs text-stone-500">
          Match {(cell.overallScore * 100).toFixed(0)}%
        </span>
        <button
          type="button"
          disabled={requesting || requested}
          onClick={() => onRequestJoin(cell.cellId)}
          className="rounded-lg bg-teal-700 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-teal-800 disabled:bg-stone-200 disabled:text-stone-600"
        >
          {requested ? "Request sent" : requesting ? "Sending..." : "Request to join"}
        </button>
      </div>
    </div>
  );
}
