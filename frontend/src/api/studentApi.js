
import axiosClient from "./axiosClient";

// =====================================================
// Career profile
// =====================================================

export async function saveManualSkills(skillsText) {
  const response = await axiosClient.post(
    "/student/profile/manual-skills",
    { skillsText }
  );

  return response.data;
}

export async function uploadResume(file) {
  if (!file) {
    throw new Error("Please select a resume file.");
  }

  const allowedTypes = [
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  ];

  const allowedExtensions = [".pdf", ".doc", ".docx"];

  const fileName = file.name.toLowerCase();

  const hasAllowedExtension = allowedExtensions.some(
    (extension) => fileName.endsWith(extension)
  );

  const hasAllowedType =
    !file.type || allowedTypes.includes(file.type);

  if (!hasAllowedExtension || !hasAllowedType) {
    throw new Error("Only PDF, DOC, and DOCX files are supported.");
  }

  const maxSize = 5 * 1024 * 1024;

  if (file.size > maxSize) {
    throw new Error("Resume file must be 5 MB or smaller.");
  }

  const formData = new FormData();
  formData.append("file", file);

  const response = await axiosClient.post(
    "/student/profile/resume",
    formData
  );

  return response.data;
}

export async function getStudentProfile() {
  const response = await axiosClient.get(
    "/student/profile"
  );

  return response.data;
}

export async function getResumeHistory() {
  const response = await axiosClient.get(
    "/student/profile/resume-history"
  );

  return response.data;
}

// =====================================================
// Resume classification consent
// =====================================================

export async function getConsentPolicy() {
  const response = await axiosClient.get(
    "/student/consent/policy"
  );

  return response.data;
}

export async function getConsentStatus() {
  const response = await axiosClient.get(
    "/student/consent/status"
  );

  return response.data;
}

export async function grantResumeClassificationConsent() {
  const response = await axiosClient.post(
    "/student/consent/grant"
  );

  return response.data;
}

export async function withdrawResumeClassificationConsent() {
  const response = await axiosClient.post(
    "/student/consent/withdraw"
  );

  return response.data;
}

// =====================================================
// Career role selection
// =====================================================

export async function getRoleSuggestions() {
  const response = await axiosClient.get(
    "/student/roles/suggestions"
  );

  return response.data;
}

export async function searchDesiredRole(desiredRole) {
  const response = await axiosClient.post(
    "/student/roles/desired",
    { desiredRole }
  );

  return response.data;
}

export async function selectRole(roleId) {
  const response = await axiosClient.post(
    "/student/roles/select",
    { roleId }
  );

  return response.data;
}

// =====================================================
// Explainable ATS
// =====================================================

export async function generateATSReport() {
  const response = await axiosClient.post(
    "/student/ats/generate"
  );

  return response.data;
}

export async function getLatestATSReport() {
  const response = await axiosClient.get(
    "/student/ats/latest"
  );

  return response.data;
}

export async function getATSHistory() {
  const response = await axiosClient.get(
    "/student/ats/history"
  );

  return response.data;
}

// =====================================================
// Skill-gap analysis
// =====================================================

export async function calculateSkillGaps() {
  const response = await axiosClient.post(
    "/student/skill-gaps/calculate"
  );

  return response.data;
}

export async function getSkillGaps() {
  const response = await axiosClient.get(
    "/student/skill-gaps"
  );

  return response.data;
}

export async function getSkillGapHistory() {
  const response = await axiosClient.get(
    "/student/skill-gaps/history"
  );

  return response.data;
}


// =====================================================
// O*NET reference-based skill-gap analysis
// =====================================================

export async function runOnetSkillGapAnalysis() {
  const response = await axiosClient.post(
    "/student/skill-gaps/onet-analysis"
  );

  return response.data;
}

export async function getLatestOnetSkillGapAnalysis() {
  const response = await axiosClient.get(
    "/student/skill-gaps/onet-analysis/latest"
  );

  return response.data;
}

// =====================================================
// Learning progress
// =====================================================

export async function updateSkillProgress(progressData) {
  const response = await axiosClient.post(
    "/student/progress",
    progressData
  );

  return response.data;
}

// =====================================================
// Learning recommendations
// =====================================================

export async function getRecommendations(skillName, type) {
  const response = await axiosClient.get(
    "/student/recommendations",
    {
      params: {
        skill: skillName,
        type,
      },
    }
  );

  return response.data;
}

// =====================================================
// Project-based learning
// =====================================================

export async function getProjectSuggestions(skillGapId) {
  const response = await axiosClient.get(
    "/student/projects/suggestions",
    {
      params: {
        skillGapId,
      },
    }
  );

  return response.data;
}

export async function getRoleProjectSuggestions() {
  const response = await axiosClient.get(
    "/student/projects/suggestions/role"
  );

  return response.data;
}

export async function selectProject(suggestionId) {
  const response = await axiosClient.post(
    "/student/projects/select",
    { suggestionId }
  );

  return response.data;
}

export async function createManualProject(projectData) {
  const response = await axiosClient.post(
    "/student/projects/manual",
    projectData
  );

  return response.data;
}

export async function getMyProjects() {
  const response = await axiosClient.get(
    "/student/projects/my-projects"
  );

  return response.data;
}

export async function updateProjectEvidence(projectId, data) {
  const id = Number(projectId);

  if (!Number.isSafeInteger(id) || id <= 0) {
    throw new Error(
      "A valid project ID is required to save project evidence."
    );
  }

  const response = await axiosClient.put(
    `/student/projects/${id}/evidence`,
    data
  );

  return response.data;
}

// =====================================================
// Evidence-aware resume content
// =====================================================

export async function generateResumeContent() {
  const response = await axiosClient.post(
    "/student/resume-content/generate"
  );

  return response.data;
}

// =====================================================
// Interviews
// =====================================================

export async function getMyInterviewSchedules() {
  const response = await axiosClient.get(
    "/student/interviews/schedules"
  );

  return response.data;
}

export async function getMyInterviewFeedback() {
  const response = await axiosClient.get(
    "/student/interviews/feedback"
  );

  return response.data;
}

// =====================================================
// Skill normalization preview (read-only)
// =====================================================

export async function getSkillNormalizationPreview() {
  const response = await axiosClient.post(
    "/student/skills/normalization/preview"
  );

  return response.data;
}


// =====================================================
// Jobspiq India market-demand snapshot (read-only)
// =====================================================

export async function getMarketDemandInsights() {
  const response = await axiosClient.get(
    "/student/market-demand"
  );

  return response.data;
}
