export interface CellSummary {
  id: string;
  name: string;
  description?: string | null;
  status: string;
  capacity: number;
  acceptingMembers: boolean;
  createdAt: string;
}
