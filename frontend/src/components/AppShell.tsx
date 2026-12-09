"use client";

import React from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Bell, Compass, FileText, Home, LogOut, Settings, ShieldCheck, UserCog, Users } from "lucide-react";
import { useAuth } from "@/features/auth/hooks/AuthContext";

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { user, ready, hasAuthority, logout } = useAuth();

  if (pathname === "/login") {
    return <main className="min-h-screen px-4 py-12">{children}</main>;
  }

  const navItems = [
    { href: "/", label: "Discover", icon: Compass, show: true },
    { href: "/cells", label: "Cells", icon: Home, show: hasAuthority("CELL:VIEW") },
    {
      href: "/memberships",
      label: "Memberships",
      icon: Users,
      show: hasAuthority("MEMBERSHIP:VIEW") || hasAuthority("MEMBERSHIP:VIEW_OWN"),
    },
    {
      href: "/notifications",
      label: "Notifications",
      icon: Bell,
      show: hasAuthority("NOTIFICATION:VIEW_OWN"),
    },
    { href: "/users", label: "Users", icon: UserCog, show: hasAuthority("USER:VIEW") },
    {
      href: "/admin",
      label: "Admin",
      icon: Settings,
      show: hasAuthority("ROLE:VIEW") || hasAuthority("PERMISSION:VIEW"),
    },
    { href: "/audit", label: "Audit", icon: FileText, show: hasAuthority("AUDIT:VIEW") },
  ].filter((item) => item.show);

  async function handleLogout() {
    await logout();
    router.push("/login");
  }

  return (
    <div className="min-h-screen bg-stone-50 text-stone-900">
      <header className="sticky top-0 z-20 border-b border-stone-200 bg-white/95 backdrop-blur-xs">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3 sm:px-6">
          <div className="flex items-center gap-6">
            <Link href="/" className="flex items-center gap-2 text-base font-semibold tracking-tight text-stone-900">
              <span className="inline-flex h-7 w-7 items-center justify-center rounded-lg bg-teal-700 text-xs font-bold text-white">
                HC
              </span>
              Home Cell
            </Link>

            <nav className="hidden items-center gap-1 md:flex">
              {navItems.map((item) => {
                const Icon = item.icon;
                const active = pathname === item.href;
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-medium transition-colors ${
                      active
                        ? "bg-teal-50 text-teal-800"
                        : "text-stone-600 hover:bg-stone-100 hover:text-stone-900"
                    }`}
                  >
                    <Icon className="h-4 w-4" />
                    {item.label}
                  </Link>
                );
              })}
            </nav>
          </div>

          <div className="flex items-center gap-3">
            {ready && user ? (
              <>
                <span className="hidden items-center gap-1.5 rounded-full border border-stone-200 bg-stone-50 px-2.5 py-1 text-xs text-stone-700 sm:inline-flex">
                  <ShieldCheck className="h-3.5 w-3.5 text-teal-700" />
                  {user.email}
                </span>
                <button
                  type="button"
                  onClick={handleLogout}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-stone-300 px-3 py-1.5 text-xs font-medium text-stone-700 hover:bg-stone-100"
                >
                  <LogOut className="h-3.5 w-3.5" />
                  Sign out
                </button>
              </>
            ) : (
              <Link
                href="/login"
                className="rounded-lg bg-teal-700 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-teal-800"
              >
                Sign in
              </Link>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-8 sm:px-6">{children}</main>
    </div>
  );
}
