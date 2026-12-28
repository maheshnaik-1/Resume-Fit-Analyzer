import { useState } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import "../styles/Signup.css";
import "../styles/themes.css";
import { apiFetch } from "../utils/api";
import { getSafeRedirectPath } from "../utils/authRedirect";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";

function Login() {
    const navigate = useNavigate();
    const location = useLocation();
    const { login, isAuthenticated, authLoading } = useAuth();
    const { toast } = useToast();

    const redirectTarget = getSafeRedirectPath(location.state, "/dashboard");

    const [email, setEmail] = useState(() => location.state?.prefillEmail || "");
    const [password, setPassword] = useState("");
    const [submitting, setSubmitting] = useState(false);

    if (authLoading) {
        return null;
    }

    if (isAuthenticated) {
        return <Navigate to={redirectTarget} replace />;
    }

    async function loginUser() {
        if (!email.trim() || !password) {
            toast.warning("Please fill all fields.");
            return;
        }

        setSubmitting(true);
        try {
            const response = await apiFetch(
                "/login",
                {
                    method: "POST",
                    headers: {
                        "Content-Type": "application/json",
                    },
                    body: JSON.stringify({
                        email: email.trim(),
                        password,
                    }),
                },
                { retryOn401: false }
            );

            const data = await response.json().catch(() => ({}));

            if (response.ok && data.success) {
                login({
                    name: data.name,
                    email: data.email,
                    accessToken: data.accessToken,
                    expiresIn: data.expiresIn,
                });

                toast.success(data.message || "Login successful");
                navigate(redirectTarget, { replace: true });
            } else {
                toast.error(data.detail || data.message || "Invalid email or password");
            }
        } catch (error) {
            console.error(error);
            toast.error("Backend connection failed. Please try again.");
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <div className="signup-container">
            <div className="signup-card">
                <h1>Resume Fit Analyzer</h1>

                <h2>Login</h2>

                <form
                    onSubmit={(e) => {
                        e.preventDefault();
                        loginUser();
                    }}
                >
                    <label className="input-label">
                        📧 Email Address
                    </label>

                    <input
                        type="email"
                        placeholder="Enter your email"
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        autoComplete="email"
                        disabled={submitting}
                    />

                    <label className="input-label">
                        🔒 Password
                    </label>

                    <input
                        type="password"
                        placeholder="Enter your password"
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        autoComplete="current-password"
                        disabled={submitting}
                    />

                    <button type="submit" disabled={submitting}>
                        {submitting ? "Logging in..." : "Login"}
                    </button>
                </form>

                <p>
                    Don't have an account?{" "}
                    <Link to="/signup">Signup</Link>
                </p>
            </div>
        </div>
    );
}

export default Login;
