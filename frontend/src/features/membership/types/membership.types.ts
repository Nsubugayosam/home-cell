export interface MembershipRequestItem {
  id: string;
  userId: string;
  cellId: string;
  status: string;
  reason?: string | null;
  createdAt: string;
  reviewedAt?: string | null;
}

export interface MembershipItem {
  id: string;
  userId: string;
  cellId: string;
  status: string;
  joinedAt: string;
  endedAt?: string | null;
}
