import AppShell from "../components/AppShell";

import {
  BrowserRouter,
  Navigate,
  Route,
  Routes,
} from "react-router-dom";

// Public pages
import Home from "../pages/Home";
import Unauthorized from "../pages/Unauthorized";

// Authentication
import Login from "../auth/Login";
import Register from "../auth/Register";
import ProtectedRoute from "../auth/ProtectedRoute";
import RoleRedirect from "../auth/RoleRedirect";

// Student pages
import StudentDashboard from "../pages/student/StudentDashboard";
import StudentProfileSetup from "../pages/student/StudentProfileSetup";
import InputPreference from "../pages/student/InputPreference";
import ResumeUpload from "../pages/student/ResumeUpload";
import ManualSkills from "../pages/student/ManualSkills";
import RoleSelection from "../pages/student/RoleSelection";
import MySkills from "../pages/student/MySkills";
import SkillNormalization from "../pages/student/SkillNormalization";

// Student analysis
import ATSReport from "../pages/student/ATSReport";
import SkillGaps from "../pages/student/SkillGaps";
import SkillGapHistory from "../pages/student/SkillGapHistory";

// Student learning and resume management
import ProgressUpdate from "../pages/student/ProgressUpdate";
import ResumeVersions from "../pages/student/ResumeVersions";
import ResumeContent from "../pages/student/ResumeContent";

// Project-based learning
import AddProject from "../pages/student/AddProject";
import MyProjects from "../pages/student/MyProjects";
import ProjectEvidence from "../pages/student/ProjectEvidence";

// Student career evidence
import CareerEvidenceProfile from "../pages/student/CareerEvidenceProfile";
import SkillEvidenceManager from "../pages/student/SkillEvidenceManager";
import CareerProfileSharing from "../pages/student/CareerProfileSharing";

// Placement cell
import PlacementCellDashboard from "../pages/placement/PlacementCellDashboard";
import StudentGroups from "../pages/placement/StudentGroups";
import SkillGapHeatmap from "../pages/placement/SkillGapHeatmap";
import GroupAnalyticsIndex from "../pages/placement/GroupAnalyticsIndex";
import InterviewSchedulePage from "../pages/interviewer/InterviewSchedulePage";
import InterviewerCandidateProfilePage from "../pages/interviewer/InterviewerCandidateProfilePage";
import QuestionGenerationPage from "../pages/interviewer/QuestionGenerationPage";
import InterviewFeedbackPage from "../pages/interviewer/InterviewFeedbackPage";
import InterviewCenter from "../pages/student/InterviewCenter";
import StudentInterviewFeedbackPage from "../pages/student/InterviewFeedbackPage";
import JoinPlacementGroup from "../pages/student/JoinPlacementGroup";

// Recruiter
import RecruiterDashboard from "../pages/recruiter/RecruiterDashboard";
import JobManagement from "../pages/recruiter/JobManagement";
import CareerProfileSearch from "../pages/recruiter/CareerProfileSearch";
import SharedCareerProfile from "../pages/recruiter/SharedCareerProfile";

// Technical interviewer
import InterviewerDashboard from "../pages/interviewer/InterviewerDashboard";
import EvidenceReviewQueue from "../pages/interviewer/EvidenceReviewQueue";
import InterviewerCandidateWorkspace from "../pages/interviewer/InterviewerCandidateWorkspace";

// Shared evidence detail
import CareerEvidenceDetail from "../pages/CareerEvidenceDetail";

// Role-based route wrappers
function StudentOnly({ children }) {
  return (
    <ProtectedRoute allowedRoles={["STUDENT"]}>
      {children}
    </ProtectedRoute>
  );
}

function RecruiterOnly({ children }) {
  return (
    <ProtectedRoute allowedRoles={["RECRUITER"]}>
      {children}
    </ProtectedRoute>
  );
}

function InterviewerOnly({ children }) {
  return (
    <ProtectedRoute allowedRoles={["TECH_INTERVIEWER"]}>
      {children}
    </ProtectedRoute>
  );
}

export default function AppRoutes() {
  return (
    <BrowserRouter>
      <AppShell>
      <Routes>
        {/* Public routes */}
        <Route path="/" element={<RoleRedirect />} />
        <Route path="/home" element={<Home />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />

        {/* Student dashboard */}
        <Route
          path="/student"
          element={
            <StudentOnly>
              <StudentDashboard />
            </StudentOnly>
          }
        />

        {/* Student profile setup */}
        <Route
          path="/student/setup"
          element={
            <StudentOnly>
              <StudentProfileSetup />
            </StudentOnly>
          }
        />

        <Route
          path="/student/input-preference"
          element={
            <StudentOnly>
              <InputPreference />
            </StudentOnly>
          }
        />

        <Route
          path="/student/resume-upload"
          element={
            <StudentOnly>
              <ResumeUpload />
            </StudentOnly>
          }
        />

        <Route
          path="/student/manual-skills"
          element={
            <StudentOnly>
              <ManualSkills />
            </StudentOnly>
          }
        />

        <Route
          path="/student/role-selection"
          element={
            <StudentOnly>
              <RoleSelection />
            </StudentOnly>
          }
        />

        <Route
          path="/student/skills"
          element={
            <StudentOnly>
              <MySkills />
            </StudentOnly>
          }
        />

        <Route
          path="/student/skill-normalization"
          element={
            <StudentOnly>
              <SkillNormalization />
            </StudentOnly>
          }
        />

        <Route path="/student/join-group/:token" element={<StudentOnly><JoinPlacementGroup /></StudentOnly>} />
        <Route path="/student/interviews" element={<StudentOnly><InterviewCenter /></StudentOnly>} />
        <Route path="/student/interview-feedback" element={<StudentOnly><StudentInterviewFeedbackPage /></StudentOnly>} />

        {/* Student analysis */}
        <Route
          path="/student/ats"
          element={
            <StudentOnly>
              <ATSReport />
            </StudentOnly>
          }
        />

        <Route
          path="/student/skill-gaps"
          element={
            <StudentOnly>
              <SkillGaps />
            </StudentOnly>
          }
        />

        <Route
          path="/student/skill-gap-history"
          element={
            <StudentOnly>
              <SkillGapHistory />
            </StudentOnly>
          }
        />

        {/* Student learning and resume management */}
        <Route
          path="/student/progress"
          element={
            <StudentOnly>
              <ProgressUpdate />
            </StudentOnly>
          }
        />

        <Route
          path="/student/resume-versions"
          element={
            <StudentOnly>
              <ResumeVersions />
            </StudentOnly>
          }
        />

        <Route
          path="/student/resume-content"
          element={
            <StudentOnly>
              <ResumeContent />
            </StudentOnly>
          }
        />

        {/* Project-based learning */}
        <Route
          path="/student/my-projects"
          element={
            <StudentOnly>
              <MyProjects />
            </StudentOnly>
          }
        />

        <Route
          path="/student/projects/new"
          element={
            <StudentOnly>
              <AddProject />
            </StudentOnly>
          }
        />

        <Route
          path="/student/projects/:projectId/evidence"
          element={
            <StudentOnly>
              <ProjectEvidence />
            </StudentOnly>
          }
        />

        {/* Compatibility with the old project-evidence URL */}
        <Route
          path="/student/project-evidence"
          element={
            <StudentOnly>
              <Navigate
                to="/student/my-projects"
                replace
              />
            </StudentOnly>
          }
        />

        {/* Student career evidence */}
        <Route
          path="/student/career-evidence"
          element={
            <StudentOnly>
              <CareerEvidenceProfile />
            </StudentOnly>
          }
        />

        <Route
          path="/student/career-evidence/claims"
          element={
            <StudentOnly>
              <SkillEvidenceManager />
            </StudentOnly>
          }
        />

        <Route
          path="/student/career-evidence/sharing"
          element={
            <StudentOnly>
              <CareerProfileSharing />
            </StudentOnly>
          }
        />

        <Route
          path="/student/career-evidence/artifacts/:artifactId"
          element={
            <StudentOnly>
              <CareerEvidenceDetail audience="student" />
            </StudentOnly>
          }
        />

        {/* Placement cell */}
        <Route
          path="/placement"
          element={
            <ProtectedRoute allowedRoles={["PLACEMENT_CELL"]}>
              <PlacementCellDashboard />
            </ProtectedRoute>
          }
        />

        <Route path="/placement/groups" element={<ProtectedRoute allowedRoles={["PLACEMENT_CELL"]}><StudentGroups /></ProtectedRoute>} />
        <Route path="/placement/analytics" element={<ProtectedRoute allowedRoles={["PLACEMENT_CELL"]}><GroupAnalyticsIndex /></ProtectedRoute>} />
        <Route path="/placement/groups/:groupId/analytics" element={<ProtectedRoute allowedRoles={["PLACEMENT_CELL"]}><SkillGapHeatmap /></ProtectedRoute>} />

        {/* Recruiter */}
        <Route
          path="/recruiter"
          element={
            <RecruiterOnly>
              <RecruiterDashboard />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/jobs"
          element={
            <RecruiterOnly>
              <JobManagement />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/career-evidence"
          element={
            <RecruiterOnly>
              <CareerProfileSearch />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/career-evidence/shared/:shareId"
          element={
            <RecruiterOnly>
              <SharedCareerProfile />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/career-evidence/shared/:shareId/evidence/:artifactId"
          element={
            <RecruiterOnly>
              <CareerEvidenceDetail audience="recruiter" accessMode="share" />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/career-evidence/candidates/:studentId"
          element={
            <RecruiterOnly>
              <SharedCareerProfile />
            </RecruiterOnly>
          }
        />

        <Route
          path="/recruiter/career-evidence/candidates/:studentId/artifacts/:artifactId"
          element={
            <RecruiterOnly>
              <CareerEvidenceDetail audience="recruiter" />
            </RecruiterOnly>
          }
        />

        {/* Technical interviewer */}
        <Route
          path="/interviewer"
          element={
            <InterviewerOnly>
              <InterviewerDashboard />
            </InterviewerOnly>
          }
        />

        <Route
          path="/interviewer/evidence-reviews"
          element={
            <InterviewerOnly>
              <EvidenceReviewQueue />
            </InterviewerOnly>
          }
        />

        <Route path="/interviewer/candidates" element={<InterviewerOnly><InterviewerCandidateWorkspace /></InterviewerOnly>} />
        <Route path="/interviewer/candidates/:studentId" element={<InterviewerOnly><InterviewerCandidateWorkspace /></InterviewerOnly>} />
        <Route path="/interviewer/candidates/:studentId/schedule" element={<InterviewerOnly><InterviewSchedulePage /></InterviewerOnly>} />
        <Route path="/interviewer/candidates/:studentId/profile" element={<InterviewerOnly><InterviewerCandidateProfilePage /></InterviewerOnly>} />
        <Route path="/interviewer/candidates/:studentId/questions" element={<InterviewerOnly><QuestionGenerationPage /></InterviewerOnly>} />
        <Route path="/interviewer/candidates/:studentId/feedback" element={<InterviewerOnly><InterviewFeedbackPage /></InterviewerOnly>} />

        {/* Unauthorized and fallback */}
        <Route
          path="/unauthorized"
          element={<Unauthorized />}
        />

        <Route
          path="*"
          element={<Navigate to="/home" replace />}
        />
      </Routes>
      </AppShell>
    </BrowserRouter>
  );
}
