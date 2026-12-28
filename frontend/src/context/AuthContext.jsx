/* eslint-disable react-refresh/only-export-components */
import {
    createContext,
    useContext,
    useState,
    useEffect,
    useCallback,
    useMemo,
} from "react";
import {
    apiFetch,
    broadcastUserUpdate,
    clearInMemoryAuth,
    hasSessionHint,
    refreshAccessToken,
    setSessionToken,
    subscribeAuthEvents,
} from "../utils/api";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
    const [user, setUser] = useState(null);
    const [authLoading, setAuthLoading] = useState(() => hasSessionHint());

    const isAuthenticated = user !== null;

    // Silently restore session on reload via HttpOnly refresh cookie (no token in localStorage).
    useEffect(() => {
        let active = true;

        async function hydrateSession() {
            if (!hasSessionHint()) {
                if (active) setAuthLoading(false);
                return;
            }
            try {
                const result = await refreshAccessToken({ force: false });
                if (active) {
                    if (result.ok && result.user) {
                        setUser(result.user);
                    } else if (!result.ok && !result.transient) {
                        setUser(null);
                    }
                }
            } catch (err) {
                console.error("Failed to hydrate auth session", err);
            } finally {
                if (active) setAuthLoading(false);
            }
        }

        hydrateSession();

        return () => {
            active = false;
        };
    }, []);

    // Keep React user state synchronized across browser tabs.
    useEffect(() => {
        const unsubscribe = subscribeAuthEvents((event) => {
            if ((event.type === "TOKEN_REFRESHED" || event.type === "USER_UPDATED") && event.user) {
                setUser(event.user);
            } else if (event.type === "LOGOUT") {
                setUser(null);
            }
        });

        const handleStorageChange = (e) => {
            if (e.key === "rfa_has_session" && e.newValue !== "true") {
                clearInMemoryAuth(false);
                setUser(null);
            }
        };
        window.addEventListener("storage", handleStorageChange);

        return () => {
            unsubscribe();
            window.removeEventListener("storage", handleStorageChange);
        };
    }, []);

    const login = useCallback((userData, maybeEmail) => {
        let name = "";
        let email = "";
        let accessToken = null;
        let expiresIn = 900;

        if (typeof userData === "object" && userData !== null) {
            name = userData.name || "";
            email = userData.email || "";
            accessToken = userData.accessToken || null;
            expiresIn = userData.expiresIn || 900;
        } else if (typeof userData === "string") {
            name = userData;
            email = maybeEmail || "";
        }

        const nextUser = { name, email };
        if (accessToken) {
            setSessionToken(accessToken, expiresIn, nextUser, true);
        }

        // Remove legacy insecure auth keys if present
        try {
            localStorage.removeItem("loggedIn");
            localStorage.removeItem("name");
            localStorage.removeItem("userEmail");
            localStorage.removeItem("email");
            localStorage.removeItem("loginEmail");
        } catch {
            // ignore storage errors
        }

        setUser(nextUser);
        setAuthLoading(false);
    }, []);

    const updateUser = useCallback((updates) => {
        if (!updates || typeof updates !== "object") return;
        setUser((prev) => {
            if (!prev) return prev;
            const next = {
                ...prev,
                ...(typeof updates.name === "string" ? { name: updates.name } : {}),
                ...(typeof updates.email === "string" ? { email: updates.email } : {}),
            };
            broadcastUserUpdate(next);
            return next;
        });
    }, []);

    const applyFreshSession = useCallback(({ accessToken, expiresIn = 900, user: nextUser }) => {
        if (accessToken) {
            setSessionToken(accessToken, expiresIn, nextUser || null, true);
        }
        if (nextUser) {
            setUser(nextUser);
        }
    }, []);

    const clearLocalSession = useCallback(() => {
        clearInMemoryAuth(true);
        setUser(null);
    }, []);

    const logout = useCallback(async () => {
        try {
            await apiFetch("/auth/logout", { method: "POST" }, { retryOn401: false });
        } catch (err) {
            console.error("Failed to call backend logout", err);
        } finally {
            clearInMemoryAuth(true);
            setUser(null);
        }
    }, []);

    const value = useMemo(
        () => ({
            user,
            isAuthenticated,
            isLoggedIn: isAuthenticated,
            authLoading,
            login,
            updateUser,
            applyFreshSession,
            clearLocalSession,
            logout,
        }),
        [user, isAuthenticated, authLoading, login, updateUser, applyFreshSession, clearLocalSession, logout]
    );

    return (
        <AuthContext.Provider value={value}>
            {children}
        </AuthContext.Provider>
    );
}

export function useAuth() {
    const context = useContext(AuthContext);
    if (!context) {
        throw new Error("useAuth must be used within an AuthProvider");
    }
    return context;
}

export default AuthContext;
