import { apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common.types";
import type { MembershipItem, MembershipRequestItem } from "../types/membership.types";

export const membershipService = {
  listRequests(page = 0, size = 20) {
    return apiFetch<PageResponse<MembershipRequestItem>>(
      `/api/v1/membership-requests?page=${page}&size=${size}`
    );
  },

  approveRequest(id: string) {
    return apiFetch<MembershipRequestItem>(`/api/v1/membership-requests/${id}/approve`, {
      method: "POST",
    });
  },

  rejectRequest(id: string, reason?: string) {
    return apiFetch<MembershipRequestItem>(`/api/v1/membership-requests/${id}/reject`, {
      method: "POST",
      body: JSON.stringify({ reason }),
    });
  },

  cancelRequest(id: string) {
    return apiFetch<MembershipRequestItem>(`/api/v1/membership-requests/${id}/cancel`, {
      method: "POST",
    });
  },

  listMemberships(page = 0, size = 20) {
    return apiFetch<PageResponse<MembershipItem>>(
      `/api/v1/memberships?page=${page}&size=${size}`
    );
  },

  endMembership(id: string) {
    return apiFetch<MembershipItem>(`/api/v1/memberships/${id}/end`, {
      method: "POST",
    });
  },

  transferMembership(id: string, targetCellId: string, reason?: string) {
    return apiFetch<MembershipItem>(`/api/v1/memberships/${id}/transfer`, {
      method: "POST",
      body: JSON.stringify({ targetCellId, reason }),
    });
  },
};
