import { z } from "zod";

export const loginSchema = z.object({
  email: z.string().email("Enter a valid email address"),
  password: z.string().min(1, "Password is required"),
});

export const otpVerifySchema = z.object({
  sessionId: z.string().min(1, "Missing OTP session"),
  otp: z.string().length(6, "Enter the 6-digit verification code"),
});

export type LoginInput = z.infer<typeof loginSchema>;
export type OtpVerifyInput = z.infer<typeof otpVerifySchema>;
