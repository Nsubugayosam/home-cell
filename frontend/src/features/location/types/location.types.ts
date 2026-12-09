export type LocationStatus = "idle" | "requesting" | "granted" | "denied" | "unavailable";

export interface Coordinates {
  latitude: number;
  longitude: number;
  accuracyMeters?: number;
}
