import axiosClient from "./axiosClient";

export async function createRecruiterJob(payload) {
  const response = await axiosClient.post("/recruiter/jobs", payload);
  return response.data;
}

export async function getRecruiterJobs() {
  const response = await axiosClient.get("/recruiter/jobs");
  return response.data;
}

export async function getJobCandidateMatches(jobId, filters = {}) {
  const response = await axiosClient.get(`/recruiter/jobs/${jobId}/matches`, { params: filters });
  return response.data;
}

export async function getJobInterviewers(jobId, department) { return (await axiosClient.get(`/recruiter/jobs/${jobId}/interviewers`, { params: department ? { department } : {} })).data; }
export async function assignJobInterviewer(jobId, shareId, interviewerId) { return (await axiosClient.post(`/recruiter/jobs/${jobId}/matches/${shareId}/assign-interviewer`, { interviewerId: Number(interviewerId) })).data; }

export async function revokeJobInterviewer(jobId, shareId, assignmentId) { return (await axiosClient.delete(`/recruiter/jobs/${jobId}/matches/${shareId}/assignments/${assignmentId}`)).data; }

export async function previewJobDescriptionSkills(payload) {
  const response = await axiosClient.post("/recruiter/jobs/skills/preview", payload);
  return response.data;
}
