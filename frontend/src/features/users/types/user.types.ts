export interface UserItem {
  id: string;
  username: string;
  email: string;
  firstName?: string | null;
  lastName?: string | null;
  status: string;
  roles?: string[];
  createdAt?: string;
}
