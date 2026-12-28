import { Link } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import "../styles/Signup.css";
import "../styles/themes.css";

function NotFound() {
    const { isAuthenticated } = useAuth();
    const target = isAuthenticated ? "/dashboard" : "/login";
    const label = isAuthenticated ? "Return to Dashboard" : "Go to Login";

    return (
        <div className="signup-container">
            <div className="signup-card" role="main" aria-labelledby="not-found-title">
                <h1>404</h1>
                <h2 id="not-found-title">Page Not Found</h2>
                <p>The page you requested does not exist or may have been moved.</p>
                <p>
                    <Link to={target}>{label}</Link>
                </p>
            </div>
        </div>
    );
}

export default NotFound;
