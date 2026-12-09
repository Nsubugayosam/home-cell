"use client";

import React, { useState } from "react";
import { useRouter } from "next/navigation";
import { loginSchema, otpVerifySchema } from "../schemas/auth.schema";
import { authService } from "../services/authService";
import { useAuth } from "../hooks/AuthContext";
import { ApiError } from "@/lib/api-client";

export function LoginForm() {
  const router = useRouter();
  const { refreshFromStorage } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [otp, setOtp] = useState("");
  const [step, setStep] = useState<"credentials" | "otp">("credentials");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleLogin(e: React.FormEvent) {
    e.preventDefault();
    setError(null);

    const parsed = loginSchema.safeParse({ email, password });
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? "Check your login details");
      return;
    }

    setSubmitting(true);
    try {
      const res = await authService.login(parsed.data);
      if (res.sessionId && !(res.token ?? res.accessToken)) {
        setSessionId(res.sessionId);
        setStep("otp");
      } else {
        refreshFromStorage();
        router.push("/");
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Unable to sign in");
    } finally {
      setSubmitting(false);
    }
  }

  async function handleVerifyOtp(e: React.FormEvent) {
    e.preventDefault();
    setError(null);

    const parsed = otpVerifySchema.safeParse({ sessionId, otp });
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? "Enter a valid 6-digit code");
      return;
    }

    setSubmitting(true);
    try {
      await authService.verifyOtp(parsed.data, email);
      refreshFromStorage();
      router.push("/");
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Invalid verification code");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto w-full max-w-md rounded-xl border border-stone-200 bg-white p-8 shadow-xs">
      <h1 className="text-2xl font-semibold tracking-tight text-stone-900">
        {step === "credentials" ? "Sign in to Home Cell" : "Enter verification code"}
      </h1>
      <p className="mt-1.5 text-sm text-stone-600">
        {step === "credentials"
          ? "Access nearby cell discovery, membership requests, and group tools."
          : `We sent a 6-digit code to ${email}.`}
      </p>

      {error && (
        <div className="mt-4 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-800">
          {error}
        </div>
      )}

      {step === "credentials" ? (
        <form onSubmit={handleLogin} className="mt-6 space-y-4">
          <div>
            <label className="block text-sm font-medium text-stone-700">Email</label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="member@church.org"
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm text-stone-900 focus:border-teal-700 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-stone-700">Password</label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm text-stone-900 focus:border-teal-700 focus:outline-none"
            />
          </div>
          <button
            type="submit"
            disabled={submitting}
            className="w-full rounded-lg bg-teal-700 px-4 py-2.5 text-sm font-medium text-white hover:bg-teal-800 disabled:opacity-60"
          >
            {submitting ? "Signing in..." : "Sign in"}
          </button>
        </form>
      ) : (
        <form onSubmit={handleVerifyOtp} className="mt-6 space-y-4">
          <div>
            <label className="block text-sm font-medium text-stone-700">6-digit code</label>
            <input
              type="text"
              maxLength={6}
              value={otp}
              onChange={(e) => setOtp(e.target.value)}
              placeholder="123456"
              className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 font-mono text-sm tracking-widest text-stone-900 focus:border-teal-700 focus:outline-none"
            />
          </div>
          <button
            type="submit"
            disabled={submitting}
            className="w-full rounded-lg bg-teal-700 px-4 py-2.5 text-sm font-medium text-white hover:bg-teal-800 disabled:opacity-60"
          >
            {submitting ? "Verifying..." : "Verify code"}
          </button>
        </form>
      )}
    </div>
  );
}
