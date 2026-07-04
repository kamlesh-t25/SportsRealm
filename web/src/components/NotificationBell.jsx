import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import PageLoader from './PageLoader';

const POLL_MS = 45000;

function relativeTime(iso) {
  if (!iso) return '';
  const diff = Date.now() - new Date(iso).getTime();
  const mins = Math.floor(diff / 60000);
  if (mins < 1) return 'just now';
  if (mins < 60) return `${mins}m ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs < 24) return `${hrs}h ago`;
  const days = Math.floor(hrs / 24);
  if (days < 7) return `${days}d ago`;
  return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

export default function NotificationBell() {
  const [open, setOpen] = useState(false);
  const [unread, setUnread] = useState(0);
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(false);
  const panelRef = useRef(null);

  async function refreshCount() {
    try {
      const { count } = await api.notificationUnreadCount();
      setUnread(count ?? 0);
    } catch {
      /* ignore when logged out */
    }
  }

  async function loadList() {
    setLoading(true);
    try {
      const list = await api.notifications();
      setItems(list);
      setUnread(list.filter((n) => !n.read).length);
    } catch {
      setItems([]);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    refreshCount();
    const id = setInterval(refreshCount, POLL_MS);
    return () => clearInterval(id);
  }, []);

  useEffect(() => {
    if (!open) return undefined;
    loadList();
    function onDocClick(e) {
      if (panelRef.current && !panelRef.current.contains(e.target)) {
        setOpen(false);
      }
    }
    document.addEventListener('mousedown', onDocClick);
    return () => document.removeEventListener('mousedown', onDocClick);
  }, [open]);

  async function handleItemClick(n) {
    if (!n.read) {
      try {
        await api.markNotificationRead(n.id);
      } catch {
        /* ignore */
      }
    }
    setOpen(false);
    setUnread((c) => Math.max(0, c - (n.read ? 0 : 1)));
  }

  async function markAllRead() {
    try {
      await api.markAllNotificationsRead();
      setItems((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnread(0);
    } catch {
      /* ignore */
    }
  }

  return (
    <div className="notification-bell" ref={panelRef}>
      <button
        type="button"
        className="notification-bell-btn"
        aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <span aria-hidden>🔔</span>
        {unread > 0 ? <span className="notification-badge">{unread > 9 ? '9+' : unread}</span> : null}
      </button>
      {open ? (
        <div className="notification-panel">
          <div className="notification-panel-head">
            <strong>Notifications</strong>
            {unread > 0 ? (
              <button type="button" className="linkish" onClick={markAllRead}>
                Mark all read
              </button>
            ) : null}
          </div>
          {loading ? (
            <PageLoader variant="compact" />
          ) : items.length === 0 ? (
            <p className="notification-empty">No notifications yet.</p>
          ) : (
            <ul className="notification-list">
              {items.slice(0, 20).map((n) => (
                <li key={n.id} className={n.read ? '' : 'unread'}>
                  <Link to={n.linkPath || '/matches'} onClick={() => handleItemClick(n)}>
                    <div className="notification-item-row">
                      {!n.read && <span className="notification-unread-dot" aria-hidden="true" />}
                      <div className="notification-item-body">
                        <strong>{n.title}</strong>
                        {n.body && <span>{n.body}</span>}
                        <time dateTime={n.createdAt}>{relativeTime(n.createdAt)}</time>
                      </div>
                    </div>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      ) : null}
    </div>
  );
}
