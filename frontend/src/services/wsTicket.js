import apiClient, { API_BASE_URL } from './apiService';

/** ws(s)://… base for the live-update connection, from the API base URL. */
export const wsBaseUrl = () => {
  const base = API_BASE_URL || '';
  if (base.startsWith('http://') || base.startsWith('https://')) return base.replace(/^http/, 'ws');
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${proto}//${window.location.host}${base.startsWith('/') ? '' : '/'}${base}`;
};

/**
 * The live-update URL with a one-time, 30-second ticket (audit 2.7). The login token never goes
 * into a WebSocket URL, where access and proxy logs would keep it: the server swaps the token
 * (sent in the Authorization header) for a ticket that works for one connection only.
 */
export async function ticketedWsUrl(path) {
  const { data } = await apiClient.post('/auth/ws-ticket');
  return `${wsBaseUrl()}${path}?ticket=${encodeURIComponent(data.ticket)}`;
}
