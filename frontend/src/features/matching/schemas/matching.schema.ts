import { z } from "zod";

export const matchingSearchSchema = z.object({
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
  radiusKm: z.number().min(0.5).max(100).optional(),
  preferredDay: z.string().optional(),
  limit: z.number().int().min(1).max(20).optional(),
});

export type MatchingSearchInput = z.infer<typeof matchingSearchSchema>;
