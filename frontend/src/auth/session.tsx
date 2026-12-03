import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";
import { authApi } from "../api/endpoints";
import type { Role, SessionInfo } from "../api/types";

export const SESSION_KEY = ["session"] as const;

export function useSession() {
  const query = useQuery({
    queryKey: SESSION_KEY,
    queryFn: authApi.session,
    staleTime: 60_000,
  });
  const session: SessionInfo | undefined = query.data;
  return {
    loading: query.isPending,
    error: query.error,
    session,
    staff: session?.accountType === "STAFF" ? session.staff : null,
    customer: session?.accountType === "CUSTOMER" ? session.customer : null,
    refetch: query.refetch,
  };
}

/** Re-reads the session and drops every cached private query (used after login/logout). */
export function useRefreshSession() {
  const queryClient = useQueryClient();
  return useCallback(async () => {
    queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== "public" });
    await queryClient.fetchQuery({ queryKey: SESSION_KEY, queryFn: authApi.session });
  }, [queryClient]);
}

export function useLogout() {
  const refresh = useRefreshSession();
  return useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      await refresh();
    }
  }, [refresh]);
}

export const ROLE_LABELS: Record<Role, string> = {
  OWNER: "Proprietário",
  STAFF: "Recepção",
  BARBER: "Barbeiro",
};

/** Where a staff account lands after signing in. */
export function staffHome(role: Role): string {
  if (role === "BARBER") return "/barbeiro";
  if (role === "STAFF") return "/administracao/agenda";
  return "/administracao";
}
