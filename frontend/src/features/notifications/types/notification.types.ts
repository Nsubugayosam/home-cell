export interface NotificationItem {
  id: string;
  userId?: string | null;
  title: string;
  message: string;
  channel: string;
  eventType: string;
  status: string;
  readAt?: string | null;
  createdAt: string;
}

export interface NotificationPage {
  content: NotificationItem[];
  unreadCount: number;
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
