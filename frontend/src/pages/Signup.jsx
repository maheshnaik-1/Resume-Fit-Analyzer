import { useState } from "react";
import "../styles/Signup.css";
import { Link, Navigate, useNavigate } from "react-router-dom";
import "../styles/themes.css";
import { apiFetch } from "../utils/api";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";

function Signup() {
    const navigate = useNavigate();
    const { login, isAuthenticated, authLoading } = useAuth();
    const { toast } = useToast();

    const [form, setForm] = useState({
        name: "",
        email: "",
        password: "",
        confirmPassword: "",
    });
    const [submitting, setSubmitting] = useState(false);

    if (authLoading) {
        return null;
    }

    if (isAuthenticated) {
        return <Navigate to="/dashboard" replace />;
    }

    const handleChange = (e) => {
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });
    };

    const handleSignup = async () => {
        if (
            !form.name.trim() ||
            !form.email.trim() ||
            !form.password.trim() ||
            !form.confirmPassword.trim()
        ) {
            toast.warning("Please fill all fields.");
            return;
        }
        if (form.password !== form.confirmPassword) {
            toast.error("Passwords do not match.");
            return;
        }

        const cleanEmail = form.email.trim().toLowerCase();
        setSubmitting(true);
        try {
            const response = await apiFetch(
                "/signup",
                {
                    method: "POST",
                    headers: {
                        "Content-Type": "application/json",
                    },
                    body: JSON.stringify({
                        name: form.name.trim(),
                        email: cleanEmail,
                        password: form.password,
                    }),
                },
                { retryOn401: false }
            );

            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                if (response.status === 409 || data.detail === "Email already exists") {
                    toast.info("This account already exists. Redirecting to Login...");
                    navigate("/login", {
                        replace: true,
                        state: { prefillEmail: cleanEmail },
                    });
                    return;
                }

                toast.error(data.detail || data.message || "Signup failed");
                return;
            }

            toast.success(data.message || "Account created successfully");

            login({
                name: data.name || form.name.trim(),
                email: data.email || cleanEmail,
                accessToken: data.accessToken,
                expiresIn: data.expiresIn,
            });

            navigate("/dashboard", { replace: true });
        } catch (error) {
            console.error(error);
            toast.error("Backend connection failed. Please try again.");
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <div className="signup-container">
            <div className="signup-card">
                <h1>Resume Fit Analyzer</h1>
                <h2>Create Account</h2>

                <form
                    onSubmit={(e) => {
                        e.preventDefault();
                        handleSignup();
                    }}
                >
                    <label className="input-label">
                        👤 Full Name
                    </label>

                    <input
                        type="text"
                        name="name"
                        placeholder="Enter your full name"
                        value={form.name}
                        onChange={handleChange}
                        autoComplete="name"
                        disabled={submitting}
                    />

                    <label className="input-label">
                        📧 Email Address
                    </label>

                    <input
                        type="email"
                        name="email"
                        placeholder="Enter your email"
                        value={form.email}
                        onChange={handleChange}
                        autoComplete="email"
                        disabled={submitting}
                    />

                    <label className="input-label">
                        🔒 Password
                    </label>

                    <input
                        type="password"
                        name="password"
                        placeholder="Enter your password"
                        value={form.password}
                        onChange={handleChange}
                        autoComplete="new-password"
                        disabled={submitting}
                    />

                    <label className="input-label">
                        🔐 Confirm Password
                    </label>

                    <input
                        type="password"
                        name="confirmPassword"
                        placeholder="Re-enter your password"
                        value={form.confirmPassword}
                        onChange={handleChange}
                        autoComplete="new-password"
                        disabled={submitting}
                    />

                    <button type="submit" disabled={submitting}>
                        {submitting ? "Creating Account..." : "Create Account"}
                    </button>
                </form>

                <p>
                    Already have an account?{" "}
                    <Link to="/login">Login</Link>
                </p>
            </div>
        </div>
    );
}

export default Signup;
