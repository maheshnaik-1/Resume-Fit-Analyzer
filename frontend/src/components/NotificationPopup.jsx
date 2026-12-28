import {
    formatNotificationTimestamp,
    getNotificationKey,
    isNotificationUnread,
} from "../utils/notificationUtils";

function NotificationPopup({
    showNotifications,
    notifications,
    unreadCount = 0,
    totalCount = 0,
    hasMore = false,
    loading = false,
    loadingMore = false,
    error = "",
    busyAll = false,
    busyIds = {},
    onNotificationClick,
    onMarkOneRead,
    onMarkAllRead,
    onDeleteOne,
    onClearAllRequest,
    onLoadMore,
    onRetry,
}) {
    if (!showNotifications) return null;

    const hasItems = Array.isArray(notifications) && notifications.length > 0;
    const controlsDisabled = loading || busyAll;

    return (
        <div
            className="notification-menu"
            role="dialog"
            aria-label="Notifications"
        >
            <div className="notification-header">
                <div className="notification-title-row">
                    <h3>Notifications</h3>
                    {unreadCount > 0 && (
                        <span
                            className="notification-unread-pill"
                            aria-label={`${unreadCount} unread`}
                        >
                            {unreadCount > 99 ? "99+" : unreadCount} unread
                        </span>
                    )}
                </div>

                {(hasItems || unreadCount > 0) && (
                    <div className="notification-header-actions">
                        <button
                            type="button"
                            className="notification-header-btn"
                            disabled={controlsDisabled || unreadCount === 0}
                            onClick={onMarkAllRead}
                            aria-label="Mark all notifications as read"
                        >
                            Mark all read
                        </button>
                        <button
                            type="button"
                            className="notification-header-btn notification-header-btn-danger"
                            disabled={controlsDisabled || totalCount === 0}
                            onClick={onClearAllRequest}
                            aria-label="Clear all notifications"
                        >
                            Clear all
                        </button>
                    </div>
                )}
            </div>

            <div className="notification-list">
                {loading && !hasItems && (
                    <div className="notification-state" role="status" aria-live="polite">
                        <div className="notification-spinner" aria-hidden="true" />
                        <div className="empty-text">Loading notifications...</div>
                    </div>
                )}

                {error && (
                    <div className="notification-error" role="alert">
                        <span>{error}</span>
                        <button
                            type="button"
                            className="notification-retry-btn"
                            onClick={onRetry}
                            disabled={loading}
                        >
                            Retry
                        </button>
                    </div>
                )}

                {!loading && !error && !hasItems && (
                    <div className="notification-empty">
                        <div className="empty-icon" aria-hidden="true">
                            📭
                        </div>
                        <div className="empty-title">No notifications yet</div>
                        <div className="empty-text">
                            Your resume activities
                            <br />
                            will appear here.
                        </div>
                    </div>
                )}

                {hasItems &&
                    notifications.map((item, index) => {
                        const isAnalysis = item.type === "analysis";
                        const unread = isNotificationUnread(item);
                        const itemId = item.id;
                        const hasStableId = itemId !== null && itemId !== undefined;
                        const itemBusy = Boolean(busyAll || (hasStableId && busyIds[itemId]));

                        return (
                            <div
                                key={getNotificationKey(item, index)}
                                className={`notification-item ${unread ? "notification-unread" : "notification-read"} ${isAnalysis ? "notification-clickable" : ""}`}
                                role={isAnalysis ? "button" : "article"}
                                tabIndex={isAnalysis ? 0 : undefined}
                                aria-label={
                                    isAnalysis
                                        ? `${unread ? "Unread: " : ""}Open analysis: ${item.message}`
                                        : `${unread ? "Unread notification: " : ""}${item.message}`
                                }
                                onClick={() => {
                                    if (isAnalysis && onNotificationClick && !itemBusy) {
                                        onNotificationClick(item);
                                    }
                                }}
                                onKeyDown={(e) => {
                                    if (
                                        e.target === e.currentTarget &&
                                        isAnalysis &&
                                        onNotificationClick &&
                                        !itemBusy &&
                                        (e.key === "Enter" || e.key === " ")
                                    ) {
                                        e.preventDefault();
                                        onNotificationClick(item);
                                    }
                                }}
                            >
                                <div className="notification-row">
                                    <div className="notification-content">
                                        <div className="notification-message">
                                            {unread && (
                                                <span
                                                    className="notification-unread-dot"
                                                    aria-hidden="true"
                                                />
                                            )}
                                            <span aria-hidden="true">
                                                {item.type === "analysis" && "📄 "}
                                                {item.type === "success" && "✅ "}
                                                {item.type === "warning" && "⚠️ "}
                                                {item.type === "error" && "❌ "}
                                            </span>
                                            <span>{item.message}</span>
                                        </div>
                                        <div className="notification-meta">
                                            <span className="notification-time">
                                                {formatNotificationTimestamp(item.created_at)}
                                            </span>
                                            {isAnalysis && item.history_id === null && (
                                                <span className="notification-legacy-tag">Legacy</span>
                                            )}
                                        </div>
                                    </div>

                                    {hasStableId && (
                                        <div className="notification-item-actions">
                                            {unread && (
                                                <button
                                                    type="button"
                                                    className="notification-action-btn"
                                                    disabled={itemBusy}
                                                    title="Mark as read"
                                                    aria-label={`Mark notification as read: ${item.message}`}
                                                    onClick={(e) => {
                                                        e.stopPropagation();
                                                        onMarkOneRead?.(item);
                                                    }}
                                                >
                                                    ✓
                                                </button>
                                            )}
                                            <button
                                                type="button"
                                                className="notification-action-btn notification-action-delete"
                                                disabled={itemBusy}
                                                title="Delete notification"
                                                aria-label={`Delete notification: ${item.message}`}
                                                onClick={(e) => {
                                                    e.stopPropagation();
                                                    onDeleteOne?.(item);
                                                }}
                                            >
                                                ×
                                            </button>
                                        </div>
                                    )}
                                </div>
                            </div>
                        );
                    })}
            </div>

            {hasMore && (
                <div className="notification-footer">
                    <button
                        type="button"
                        className="notification-load-more-btn"
                        disabled={loadingMore || busyAll}
                        onClick={onLoadMore}
                    >
                        {loadingMore ? "Loading..." : `Load more (${totalCount - notifications.length} remaining)`}
                    </button>
                </div>
            )}
        </div>
    );
}

export default NotificationPopup;
