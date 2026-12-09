"use client";

import React from "react";
import Link from "next/link";
import { NearbyCellExplorer } from "@/features/matching/components/NearbyCellExplorer";
import { useAuth } from "@/features/auth/hooks/AuthContext";

export default function HomePage() {
  const { user, ready } = useAuth();

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-stone-900">
            Find a nearby cell group
          </h1>
          <p className="mt-1 text-sm text-stone-600">
            Discover active home cells near you and request to join in a couple of clicks.
          </p>
        </div>

        {ready && !user && (
          <Link
            href="/login"
            className="inline-flex items-center justify-center rounded-lg bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800"
          >
            Sign in to search & join
          </Link>
        )}
      </div>

      <NearbyCellExplorer />
    </div>
  );
}
