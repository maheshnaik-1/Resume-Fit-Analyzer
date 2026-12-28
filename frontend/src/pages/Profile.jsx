import { lazy, Suspense, useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import "../styles/profilePage.css";
import "../styles/themes.css";
import { apiFetch } from "../utils/api";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import { buildDashboardReturnUrl } from "../utils/previewState";
import ConfirmModal from "../components/ConfirmModal";

const AiSettingsCard = lazy(() => import("../components/AiSettingsCard"));

function Profile() {
    const navigate = useNavigate();
    const location = useLocation();
    const { user, updateUser, applyFreshSession, clearLocalSession } = useAuth();
    const { toast } = useToast();

    const [profileLoading, setProfileLoading] = useState(true);
    const [profileError, setProfileError] = useState("");
    const [stats, setStats] = useState({ totalAnalyses: 0, unreadNotifications: 0 });

    const [name, setName] = useState(user?.name || "");
    const [email, setEmail] = useState(user?.email || "");
    const [savingProfile, setSavingProfile] = useState(false);

    const [currentPassword, setCurrentPassword] = useState("");
    const [newPassword, setNewPassword] = useState("");
    const [confirmPassword, setConfirmPassword] = useState("");
    const [savingPassword, setSavingPassword] = useState(false);

    const [deletePassword, setDeletePassword] = useState("");
    const [showDeleteModal, setShowDeleteModal] = useState(false);
    const [deletingAccount, setDeletingAccount] = useState(false);

    useEffect(() => {
        let active = true;

        async function loadProfile() {
            setProfileLoading(true);
            setProfileError("");
            try {
                const response = await apiFetch("/profile");
                const data = await response.json().catch(() => ({}));
                if (!response.ok) {
                    if (active) {
                        setProfileError(data.detail || "Unable to load profile details.");
                    }
                    return;
                }
                if (active) {
                    setName(data.name || "");
                    setEmail(data.email || "");
                    setStats({
                        totalAnalyses: data.totalAnalyses ?? 0,
                        unreadNotifications: data.unreadNotifications ?? 0,
                    });
                }
            } catch (err) {
                console.error("Failed to fetch profile", err);
                if (active) {
                    setProfileError("Backend connection failed. Please try again.");
                }
            } finally {
                if (active) {
                    setProfileLoading(false);
                }
            }
        }

        loadProfile();

        return () => {
            active = false;
        };
    }, []);

    const handleSaveProfile = async (e) => {
        e.preventDefault();
        const cleanName = name.trim();
        const cleanEmail = email.trim().toLowerCase();

        if (!cleanName || !cleanEmail) {
            toast.warning("Name and email are required.");
            return;
        }

        setSavingProfile(true);
        try {
            const response = await apiFetch("/profile", {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ name: cleanName, email: cleanEmail }),
            });
            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                toast.error(data.detail || data.message || "Unable to update profile.");
                return;
            }

            setName(data.name || cleanName);
            setEmail(data.email || cleanEmail);
            updateUser({ name: data.name || cleanName, email: data.email || cleanEmail });
            toast.success(
                data.emailChanged
                    ? "Profile and email updated. Existing history and notifications were preserved."
                    : "Profile updated successfully."
            );
        } catch (err) {
            console.error("Profile update failed", err);
            toast.error("Backend connection failed. Please try again.");
        } finally {
            setSavingProfile(false);
        }
    };

    const handleChangePassword = async (e) => {
        e.preventDefault();
        if (!currentPassword || !newPassword || !confirmPassword) {
            toast.warning("Please fill all password fields.");
            return;
        }
        if (newPassword.length < 6) {
            toast.warning("New password must be at least 6 characters.");
            return;
        }
        if (newPassword !== confirmPassword) {
            toast.error("New password and confirmation do not match.");
            return;
        }

        setSavingPassword(true);
        try {
            const response = await apiFetch("/profile/password", {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ currentPassword, newPassword, confirmPassword }),
            });
            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                toast.error(data.detail || data.message || "Unable to change password.");
                return;
            }

            if (data.accessToken) {
                applyFreshSession({
                    accessToken: data.accessToken,
                    expiresIn: data.expiresIn || 900,
                    user: { name: name || user?.name || "", email: email || user?.email || "" },
                });
            }

            setCurrentPassword("");
            setNewPassword("");
            setConfirmPassword("");
            toast.success("Password updated. Other active sessions were signed out.");
        } catch (err) {
            console.error("Password change failed", err);
            toast.error("Backend connection failed. Please try again.");
        } finally {
            setSavingPassword(false);
        }
    };

    const handleRequestDelete = (e) => {
        e.preventDefault();
        if (!deletePassword) {
            toast.warning("Please enter your current password to delete your account.");
            return;
        }
        setShowDeleteModal(true);
    };

    const handleConfirmDelete = async () => {
        setShowDeleteModal(false);
        setDeletingAccount(true);
        try {
            const response = await apiFetch("/profile", {
                method: "DELETE",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ currentPassword: deletePassword }),
            });
            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                toast.error(data.detail || data.message || "Unable to delete account.");
                return;
            }

            setDeletePassword("");
            clearLocalSession();
            toast.info("Your account and saved data have been permanently deleted.");
            navigate("/login", { replace: true });
        } catch (err) {
            console.error("Account deletion failed", err);
            toast.error("Backend connection failed. Please try again.");
        } finally {
            setDeletingAccount(false);
        }
    };

    const displayName = name || user?.name || "User";
    const displayEmail = email || user?.email || "";
    const initial = displayName.charAt(0).toUpperCase();

    return (
        <div className="profile-page-container">
            <div className="profile-page-header">
                <button
                    type="button"
                    className="profile-back-btn"
                    onClick={() =>
                        navigate(buildDashboardReturnUrl(location.state), {
                            state: location.state,
                        })
                    }
                    aria-label="Back to Dashboard"
                >
                    <svg
                        width="16"
                        height="16"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        aria-hidden="true"
                    >
                        <path d="M19 12H5M12 19l-7-7 7-7" />
                    </svg>
                    <span>Back</span>
                </button>
                <div className="profile-page-title-block">
                    <h1>Account Settings</h1>
                    <p>Manage your profile, password, and account security.</p>
                </div>
            </div>

            {profileLoading ? (
                <div className="profile-card profile-loading-state" role="status" aria-live="polite">
                    Loading profile details...
                </div>
            ) : profileError ? (
                <div className="profile-card profile-error-state" role="alert">
                    {profileError}
                </div>
            ) : (
                <>
                    <section className="profile-card" aria-label="Account Overview">
                        <div className="profile-summary-row">
                            <div className="profile-summary-avatar" aria-hidden="true">
                                {initial}
                            </div>
                            <div className="profile-summary-info">
                                <div className="profile-summary-name">{displayName}</div>
                                <div className="profile-summary-email">{displayEmail}</div>
                            </div>
                            <div className="profile-summary-stats">
                                <div className="profile-stat-pill">
                                    <span>Analyses</span>
                                    <strong>{stats.totalAnalyses}</strong>
                                </div>
                                <div className="profile-stat-pill">
                                    <span>Unread Alerts</span>
                                    <strong>{stats.unreadNotifications}</strong>
                                </div>
                            </div>
                        </div>
                    </section>

                    <section className="profile-card" aria-labelledby="edit-profile-heading">
                        <h2 id="edit-profile-heading">Profile Information</h2>
                        <p className="profile-card-desc">
                            Updating your email automatically keeps your resume history and notifications linked to your account.
                        </p>
                        <form className="profile-form" onSubmit={handleSaveProfile}>
                            <div className="profile-field">
                                <label htmlFor="profile-name">Full Name</label>
                                <input
                                    id="profile-name"
                                    type="text"
                                    value={name}
                                    onChange={(e) => setName(e.target.value)}
                                    autoComplete="name"
                                    maxLength={100}
                                    disabled={savingProfile}
                                    required
                                />
                            </div>
                            <div className="profile-field">
                                <label htmlFor="profile-email">Email Address</label>
                                <input
                                    id="profile-email"
                                    type="email"
                                    value={email}
                                    onChange={(e) => setEmail(e.target.value)}
                                    autoComplete="email"
                                    maxLength={150}
                                    disabled={savingProfile}
                                    required
                                />
                            </div>
                            <div className="profile-form-actions">
                                <button
                                    type="submit"
                                    className="profile-btn profile-btn-primary"
                                    disabled={savingProfile}
                                >
                                    {savingProfile ? "Saving..." : "Save Changes"}
                                </button>
                            </div>
                        </form>
                    </section>

                    <section className="profile-card" aria-labelledby="change-password-heading">
                        <h2 id="change-password-heading">Change Password</h2>
                        <p className="profile-card-desc">
                            Changing your password keeps this browser signed in and revokes all other active sessions.
                        </p>
                        <form className="profile-form" onSubmit={handleChangePassword}>
                            <div className="profile-field">
                                <label htmlFor="current-password">Current Password</label>
                                <input
                                    id="current-password"
                                    type="password"
                                    value={currentPassword}
                                    onChange={(e) => setCurrentPassword(e.target.value)}
                                    autoComplete="current-password"
                                    disabled={savingPassword}
                                    required
                                />
                            </div>
                            <div className="profile-field">
                                <label htmlFor="new-password">New Password</label>
                                <input
                                    id="new-password"
                                    type="password"
                                    value={newPassword}
                                    onChange={(e) => setNewPassword(e.target.value)}
                                    autoComplete="new-password"
                                    minLength={6}
                                    maxLength={100}
                                    disabled={savingPassword}
                                    required
                                />
                            </div>
                            <div className="profile-field">
                                <label htmlFor="confirm-new-password">Confirm New Password</label>
                                <input
                                    id="confirm-new-password"
                                    type="password"
                                    value={confirmPassword}
                                    onChange={(e) => setConfirmPassword(e.target.value)}
                                    autoComplete="new-password"
                                    minLength={6}
                                    maxLength={100}
                                    disabled={savingPassword}
                                    required
                                />
                            </div>
                            <div className="profile-form-actions">
                                <button
                                    type="submit"
                                    className="profile-btn profile-btn-primary"
                                    disabled={savingPassword}
                                >
                                    {savingPassword ? "Updating..." : "Update Password"}
                                </button>
                            </div>
                        </form>
                    </section>

                    <Suspense
                        fallback={
                            <section className="profile-card" aria-busy="true">
                                <p className="profile-card-desc">Loading AI settings...</p>
                            </section>
                        }
                    >
                        <AiSettingsCard />
                    </Suspense>

                    <section className="profile-card profile-card-danger" aria-labelledby="delete-account-heading">
                        <h2 id="delete-account-heading">Delete Account</h2>
                        <p className="profile-card-desc">
                            Permanently delete your account, resume analysis history, notifications, and active sessions. This action cannot be undone.
                        </p>
                        <form className="profile-form" onSubmit={handleRequestDelete}>
                            <div className="profile-field">
                                <label htmlFor="delete-password">Confirm with Current Password</label>
                                <input
                                    id="delete-password"
                                    type="password"
                                    value={deletePassword}
                                    onChange={(e) => setDeletePassword(e.target.value)}
                                    autoComplete="current-password"
                                    disabled={deletingAccount}
                                    required
                                />
                            </div>
                            <div className="profile-form-actions">
                                <button
                                    type="submit"
                                    className="profile-btn profile-btn-danger"
                                    disabled={deletingAccount}
                                >
                                    {deletingAccount ? "Deleting..." : "Delete Account"}
                                </button>
                            </div>
                        </form>
                    </section>
                </>
            )}

            <ConfirmModal
                open={showDeleteModal}
                title="Delete Account"
                message="Are you sure you want to permanently delete your account, resume history, and notifications? This cannot be undone."
                confirmLabel="Delete Account"
                cancelLabel="Cancel"
                destructive={true}
                onConfirm={handleConfirmDelete}
                onCancel={() => setShowDeleteModal(false)}
            />
        </div>
    );
}

export default Profile;
