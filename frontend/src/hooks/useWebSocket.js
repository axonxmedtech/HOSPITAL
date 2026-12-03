import { useEffect, useRef } from 'react';
import authService from '../services/authService';
import { ticketedWsUrl } from '../services/wsTicket';
import { announceDataChanged } from './useLiveRefresh';

/** A tab away for longer than this reloads once when it is looked at again. */
const AWAY_MS = 20000;

/**
 * useWebSocket - Custom hook for managing multi-tenant real-time WebSocket sync.
 * Handles auto-reconnection with exponential backoff and synchronizes profile settings
 * or triggers silent data reload.
 *
 * @param {Object} user - The current logged in user state
 * @param {Function} setUser - React state setter for the logged in user
 * @param {Function} loadData - Silent data reload trigger function
 */
export default function useWebSocket(user, setUser, loadData) {
  const wsRef = useRef(null);
  const reconnectTimeoutRef = useRef(null);
  const delayRef = useRef(1000); // Start with 1 second delay for reconnection
  const connectedOnceRef = useRef(false);

  // Store latest references to avoid stale closures
  const userRef = useRef(user);
  const setUserRef = useRef(setUser);
  const loadDataRef = useRef(loadData);

  useEffect(() => {
    userRef.current = user;
    setUserRef.current = setUser;
    loadDataRef.current = loadData;
  });

  const aliveRef = useRef(true);

  const connect = async () => {
    const currentUser = userRef.current;
    if (!currentUser || !currentUser.hospitalId) return;

    // Cleanup existing connection
    if (wsRef.current) {
      wsRef.current.close();
      wsRef.current = null;
    }

    // A one-time ticket, never the login token, goes into the URL (audit 2.7).
    let wsUrl;
    try {
      wsUrl = await ticketedWsUrl(`/ws/hospital/${currentUser.hospitalId}`);
    } catch {
      // No ticket (offline, server restarting): try again on the usual back-off.
      if (aliveRef.current) scheduleReconnect();
      return;
    }
    // Unmounted, logged out or switched facility while the ticket was on its way.
    if (!aliveRef.current || userRef.current?.hospitalId !== currentUser.hospitalId) return;

    const ws = new WebSocket(wsUrl);
    wsRef.current = ws;

    ws.onopen = () => {
      delayRef.current = 1000;
      // A reconnect (network blip, server restart, proxy idle timeout): changes made while the
      // connection was down were never pushed, so catch up once.
      if (connectedOnceRef.current) catchUp();
      connectedOnceRef.current = true;
    };

    ws.onmessage = async (event) => {
      try {
        const data = JSON.parse(event.data);
        if (data.type === 'SETTINGS_UPDATED') {
          try {
            const profile = await authService.getProfile();
            const updatedUser = authService.updateCurrentUser(profile);
            if (setUserRef.current && updatedUser) {
              setUserRef.current(updatedUser);
            }
          } catch (err) {
            // profile sync failed silently
          }
        } else if (data.type === 'REFRESH_DATA') {
          if (loadDataRef.current) {
            loadDataRef.current(false);
          }
          // Panels and views that load their own data reload too (useLiveRefresh).
          announceDataChanged();
        } else if (data.type === 'PRESETS_UPDATED') {
          // Preset lists are owned by self-contained components (managers,
          // consultation dropdowns). Fan out via a window event so they can
          // reload without opening their own WebSocket connections.
          globalThis.dispatchEvent(new CustomEvent('hms:presets-updated'));
        }
      } catch (err) {
        // message parse failed silently
      }
    };

    ws.onclose = () => {
      wsRef.current = null;
      scheduleReconnect();
    };

    ws.onerror = () => {
      ws.close();
    };
  };

  /** Reload the dashboard and every live panel once, silently. */
  const catchUp = () => {
    if (loadDataRef.current) loadDataRef.current(false);
    announceDataChanged();
  };

  const scheduleReconnect = () => {
    if (reconnectTimeoutRef.current) return;

    // Exponential backoff with a cap of 30 seconds
    const delay = delayRef.current;
    delayRef.current = Math.min(delay * 2, 30000);

    reconnectTimeoutRef.current = setTimeout(() => {
      reconnectTimeoutRef.current = null;
      void connect(); // handles its own failures (retries on the back-off)
    }, delay);
  };

  // Coming back to a tab after a while: the browser may have paused the socket, so reload once.
  useEffect(() => {
    let hiddenAt = null;
    const onVisibility = () => {
      if (document.hidden) {
        hiddenAt = Date.now();
      } else if (hiddenAt && Date.now() - hiddenAt > AWAY_MS) {
        hiddenAt = null;
        catchUp();
      }
    };
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, []);

  useEffect(() => {
    aliveRef.current = true;
    void connect(); // handles its own failures (retries on the back-off)

    return () => {
      aliveRef.current = false;
      if (wsRef.current) {
        // Remove onclose listener to prevent reconnect when deliberately unmounting
        wsRef.current.onclose = null;
        wsRef.current.close();
        wsRef.current = null;
      }
      if (reconnectTimeoutRef.current) {
        clearTimeout(reconnectTimeoutRef.current);
        reconnectTimeoutRef.current = null;
      }
    };
  }, [user?.hospitalId]); // Reconnect if hospitalId changes (e.g. login/logout)
}
