import { apiFetch } from "@/lib/api-client";
import type { MatchingSearchInput } from "../schemas/matching.schema";
import type { MatchingSearchResponse } from "../types/matching.types";

export const matchingService = {
  search(input: MatchingSearchInput): Promise<MatchingSearchResponse> {
    return apiFetch<MatchingSearchResponse>("/api/v1/matching/search", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },
};
