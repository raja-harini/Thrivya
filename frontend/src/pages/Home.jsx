import { Link } from "react-router-dom";
import "../styles/auth.css";

const highlights = [
  ["01", "Resume intelligence", "Understand your resume with explainable ATS insights."],
  ["02", "Skill-gap analysis", "See prioritized skills aligned with your career goals."],
  ["03", "Career growth", "Build evidence through learning, projects and progress."],
  ["04", "Opportunity matching", "Share your profile for relevant recruiter opportunities."],
];

export default function Home() {
  return (
    <main className="auth-page home-page">
      <section className="auth-brand-panel home-brand-panel">
        <div className="auth-brand-copy">
          <span className="auth-kicker">AI-POWERED CAREER INTELLIGENCE</span>
          <h2>Make your next career move <em>with confidence.</em></h2>
          <p>Turn your skills, experience and learning into a clear, evidence-aware path toward the opportunities you want.</p>
        </div>
        <figure className="auth-logo-stage home-logo-stage">
          <img src="/thrivya-logo.webp" alt="THRIVYA official logo" />
        </figure>
        <div className="home-highlight-grid">
          {highlights.map(([number, title, description]) => (
            <article className="home-highlight" key={number}>
              <span>{number}</span>
              <div><strong>{title}</strong><small>{description}</small></div>
            </article>
          ))}
        </div>
        <div className="auth-brand-footer"><span>DISCOVER</span><i /><span>DEVELOP</span><i /><span>DEMONSTRATE</span></div>
      </section>
      <section className="auth-form-side home-form-side">
        <div className="auth-card home-card">
          <p className="brand">WELCOME TO THRIVYA</p>
          <h1>Your career journey starts here.</h1>
          <p className="auth-description">A smarter workspace for understanding your strengths, closing skill gaps and showcasing what you can do.</p>
          <div className="home-cta-stack">
            <Link to="/login" className="primary-button home-primary-cta"><span>Login to your workspace</span><span aria-hidden="true">→</span></Link>
            <Link to="/register" className="secondary-button home-secondary-cta"><span>Create a new account</span><span aria-hidden="true">＋</span></Link>
          </div>
          <div className="home-divider"><span>BUILT FOR YOUR CAREER ECOSYSTEM</span></div>
          <div className="home-role-list"><span>Students</span><span>Placement teams</span><span>Recruiters</span><span>Interviewers</span></div>
          <p className="auth-footer home-auth-footer">Your skills. Your evidence. Your next opportunity.</p>
        </div>
        <p className="auth-side-note">THRIVYA · AI CAREER INTELLIGENCE PLATFORM</p>
      </section>
    </main>
  );
}
