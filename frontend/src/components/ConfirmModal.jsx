import { useEffect, useRef } from "react";
import "../styles/confirmModal.css";

function ConfirmModal({
    open,
    title = "Confirm Action",
    message,
    confirmLabel = "Confirm",
    cancelLabel = "Cancel",
    destructive = false,
    onConfirm,
    onCancel,
}) {
    const cancelBtnRef = useRef(null);

    useEffect(() => {
        if (!open) return undefined;
        cancelBtnRef.current?.focus();

        const handleKeyDown = (event) => {
            if (event.key === "Escape") {
                event.stopPropagation();
                onCancel();
            }
        };
        window.addEventListener("keydown", handleKeyDown);
        return () => window.removeEventListener("keydown", handleKeyDown);
    }, [open, onCancel]);

    if (!open) return null;

    return (
        <div
            className="confirm-modal-backdrop"
            onClick={onCancel}
            role="presentation"
        >
            <div
                className="confirm-modal-dialog"
                role="alertdialog"
                aria-modal="true"
                aria-labelledby="confirm-modal-title"
                aria-describedby="confirm-modal-message"
                onClick={(e) => e.stopPropagation()}
            >
                <h2 id="confirm-modal-title" className="confirm-modal-title">
                    {title}
                </h2>
                <p id="confirm-modal-message" className="confirm-modal-message">
                    {message}
                </p>
                <div className="confirm-modal-actions">
                    <button
                        ref={cancelBtnRef}
                        type="button"
                        className="confirm-modal-btn confirm-modal-cancel"
                        onClick={onCancel}
                    >
                        {cancelLabel}
                    </button>
                    <button
                        type="button"
                        className={`confirm-modal-btn ${destructive ? "confirm-modal-danger" : "confirm-modal-primary"}`}
                        onClick={onConfirm}
                    >
                        {confirmLabel}
                    </button>
                </div>
            </div>
        </div>
    );
}

export default ConfirmModal;
