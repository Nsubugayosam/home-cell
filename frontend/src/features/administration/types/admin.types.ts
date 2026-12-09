export interface RoleItem {
  id: string;
  roleName: string;
  description?: string | null;
  status: string;
}

export interface PermissionItem {
  id: string;
  resource: string;
  action: string;
  description?: string | null;
}

export interface SessionItem {
  id: string;
  issuedAt: string;
  expiresAt: string;
  ipAddress?: string | null;
  userAgent?: string | null;
}
