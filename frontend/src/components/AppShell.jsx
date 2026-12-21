import { useState } from "react";
import { Link, NavLink, useLocation } from "react-router-dom";
import LogoutButton from "./LogoutButton";

const NAV = {
  STUDENT: [
    ["OVERVIEW", [["⌂", "Dashboard", "/student"]]],
    ["CAREER SETUP", [["◎", "Profile setup", "/student/setup"], ["⇧", "Resume upload", "/student/resume-upload"], ["✎", "Manual skills", "/student/manual-skills"], ["◈", "Learning preferences", "/student/input-preference"], ["✦", "Role suggestions", "/student/role-selection"], ["▤", "My skills", "/student/skills"], ["⌕", "Skill normalization", "/student/skill-normalization"]]],
    ["INSIGHTS", [["◉", "ATS analysis", "/student/ats"], ["⌁", "Skill gaps", "/student/skill-gaps"], ["◷", "Gap history", "/student/skill-gap-history"], ["▥", "Resume versions", "/student/resume-versions"]]],
    ["GROWTH", [["↗", "Learning progress", "/student/progress"], ["◇", "My projects", "/student/my-projects"], ["✧", "Resume content", "/student/resume-content"]]],
    ["CAREER EVIDENCE", [["⬡", "Evidence profile", "/student/career-evidence"], ["✓", "Skill claims", "/student/career-evidence/claims"], ["⇄", "Recruiter sharing", "/student/career-evidence/sharing"]]],
    ["INTERVIEWS", [["▣", "Interview schedule", "/student/interviews"], ["☷", "Interview feedback", "/student/interview-feedback"]]],
  ],
  PLACEMENT_CELL: [
    ["OVERVIEW", [["⌂", "Dashboard", "/placement"]]],
    ["STUDENT MANAGEMENT", [["▦", "Student groups", "/placement/groups"], ["▥", "Aggregate analytics", "/placement/analytics"]]],
  ],
  RECRUITER: [
    ["OVERVIEW", [["⌂", "Dashboard", "/recruiter"]]],
    ["HIRING WORKSPACE", [["▤", "Job descriptions", "/recruiter/jobs"], ["⌕", "Shared candidates", "/recruiter/career-evidence"]]],
  ],
  TECH_INTERVIEWER: [
    ["OVERVIEW", [["⌂", "Dashboard", "/interviewer"]]],
    ["INTERVIEW WORKSPACE", [["▣", "Assigned candidates", "/interviewer/candidates"], ["✓", "Evidence reviews", "/interviewer/evidence-reviews"]]],
  ],
};
const ROLE_NAMES = { STUDENT: "Student workspace", PLACEMENT_CELL: "Placement workspace", RECRUITER: "Recruiter workspace", TECH_INTERVIEWER: "Interviewer workspace" };

export default function AppShell({ children }) {
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const user = (() => {
    try {
      return JSON.parse(localStorage.getItem("thrivyaUser") || "{}");
    } catch {
      // Keep the default empty user when stored data is invalid.
      return {};
    }
  })();
  const role = user.accountRole;
  const nav = NAV[role];
  const publicPage = ["/", "/home", "/login", "/register"].includes(location.pathname) || !nav;
  const activeLabel = nav?.flatMap(([, items]) => items).find(([, , path]) => location.pathname === path || (path !== "/student" && path !== "/placement" && path !== "/recruiter" && path !== "/interviewer" && location.pathname.startsWith(path + "/")))?.[1] || ROLE_NAMES[role] || "Workspace";

  if (publicPage) return <>{children}</>;

  return (
    <div className={`app-shell ${collapsed ? "sidebar-collapsed" : ""}`}>
      <div className={`mobile-scrim ${menuOpen ? "visible" : ""}`} onClick={() => setMenuOpen(false)} />
      <aside className={`app-sidebar ${menuOpen ? "mobile-open" : ""}`}>
        <Link to={`/${role === "STUDENT" ? "student" : role === "PLACEMENT_CELL" ? "placement" : role === "RECRUITER" ? "recruiter" : "interviewer"}`} className="sidebar-brand" onClick={() => setMenuOpen(false)}>
          <img src="/thrivya-logo.webp" alt="Thrivya" />
          <span><strong>THRIVYA</strong><small>CAREER INTELLIGENCE</small></span>
        </Link>
        <div className="workspace-chip"><span className="workspace-dot" />{ROLE_NAMES[role]}</div>
        <nav className="sidebar-nav" aria-label="Main navigation">
          {nav.map(([group, items]) => <section className="nav-group" key={group}>
            <p className="nav-group-label">{group}</p>
            {items.map(([icon, label, path]) => <NavLink key={path} to={path} end={["/student","/placement","/recruiter","/interviewer"].includes(path)} onClick={() => setMenuOpen(false)} className={({isActive}) => `nav-link ${isActive ? "active" : ""}`}>
              <span className="nav-icon" aria-hidden="true">{icon}</span><span className="nav-label">{label}</span>
            </NavLink>)}
          </section>)}
        </nav>
        <div className="sidebar-bottom">
          <div className="sidebar-note"><span>✦</span><div><b>Build with purpose</b><small>Every skill. Every step. Your next opportunity.</small></div></div>
          <div className="sidebar-user"><div className="user-avatar">{(user.userName || user.name || user.email || "T").charAt(0).toUpperCase()}</div><div className="user-meta"><b>{user.userName || user.name || "Thrivya user"}</b><small>{user.email || ROLE_NAMES[role]}</small></div></div>
        </div>
      </aside>
      <section className="app-main">
        <header className="app-topbar">
          <button className="mobile-menu-button" onClick={() => setMenuOpen(true)} aria-label="Open navigation">☰</button>
          <div className="topbar-context"><span className="topbar-eyebrow">THRIVYA / WORKSPACE</span><strong>{activeLabel}</strong></div>
          <div className="topbar-actions"><span className="secure-pill"><i /> Secure workspace</span><button className="collapse-button" onClick={() => setCollapsed(v => !v)} title="Collapse or expand sidebar">{collapsed ? "⇥" : "⇤"}</button><LogoutButton /></div>
        </header>
        <main className="app-content">{children}</main>
        <footer className="app-footer"><span>© {new Date().getFullYear()} THRIVYA</span><span>AI-powered career intelligence · Evidence-aware by design</span></footer>
      </section>
    </div>
  );
}
