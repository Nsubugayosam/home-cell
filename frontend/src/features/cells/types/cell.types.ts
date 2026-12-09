export interface CellSummary {
  id: string;
  name: string;
  description?: string | null;
  status: string;
  capacity: number;
  acceptingMembers: boolean;
  createdAt: string;
}

export interface CellDetail extends CellSummary {
  location?: {
    latitude?: number | null;
    longitude?: number | null;
    locationType?: string;
    privacyFiltered?: boolean;
  } | null;
  schedules?: Array<{
    id: string;
    dayOfWeek: string;
    startTime: string;
    endTime: string;
    frequency: string;
  }>;
}
