import { useNavigate } from "react-router-dom";

export default function DashboardCard({ title, role, email, message, children }) {
  const navigate = useNavigate();

  function handleLogout() {
    localStorage.removeItem("thrivyaToken");
    localStorage.removeItem("thrivyaUser");
    navigate("/login", { replace: true });
  }

  return (
    <section className="thrivya-dashboard-frame">
      <header className="thrivya-dashboard-heading">
        <div>
          <span className="thrivya-dashboard-eyebrow">THRIVYA · CAREER INTELLIGENCE</span>
          <h1>{title}</h1>
          <div className="thrivya-dashboard-meta">
            <span className="thrivya-role-pill">{role}</span>
            <span>{message}</span>
          </div>
          {email && <p className="thrivya-dashboard-email">Workspace account: <strong>{email}</strong></p>}
        </div>
        <button type="button" className="thrivya-dashboard-logout" onClick={handleLogout}>Logout</button>
      </header>
      <div className="thrivya-dashboard-body">{children}</div>
    </section>
  );
}
