export interface CellRecommendation {
  cellId: string;
  cellName: string;
  locationType: string;
  latitude?: number | null;
  longitude?: number | null;
  distanceMeters: number;
  distanceKm: number;
  availableSpots: number;
  capacity: number;
  meetingDay?: string | null;
  meetingStartTime?: string | null;
  meetingEndTime?: string | null;
  overallScore: number;
}

export interface MatchingSearchResponse {
  algorithmVersion: string;
  searchRadiusKm: number;
  totalEligible: number;
  recommendations: CellRecommendation[];
}
