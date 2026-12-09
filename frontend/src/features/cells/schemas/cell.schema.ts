import { z } from "zod";

export const createCellSchema = z.object({
  name: z.string().min(2, "Cell name must be at least 2 characters").max(255),
  description: z.string().max(1000).optional(),
  capacity: z.number().int().min(1, "Capacity must be at least 1"),
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
  locationType: z.enum(["PRIVATE", "PUBLIC", "APPROXIMATE"]),
  dayOfWeek: z.enum([
    "SUNDAY",
    "MONDAY",
    "TUESDAY",
    "WEDNESDAY",
    "THURSDAY",
    "FRIDAY",
    "SATURDAY",
  ]),
  startTime: z.string().min(4),
  endTime: z.string().min(4),
});

export type CreateCellInput = z.infer<typeof createCellSchema>;
