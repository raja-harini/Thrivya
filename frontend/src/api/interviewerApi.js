import axiosClient from "./axiosClient";
export async function getAssignedEvidence(){return (await axiosClient.get("/interviewer/evidence-reviews/assigned")).data;}
export async function getInterviewerAssignments(){return (await axiosClient.get("/interviewer/assignments")).data;}
export async function getInterviewerCandidate(studentId){return (await axiosClient.get(`/interviewer/candidates/${studentId}`)).data;}
export async function generateInterviewQuestions(studentId){return (await axiosClient.get(`/interviewer/candidates/${studentId}/questions`)).data;}
export async function saveInterviewFeedback(studentId,payload){return (await axiosClient.post(`/interviewer/candidates/${studentId}/feedback`,payload)).data;}

export async function scheduleInterview(studentId, payload) { return (await axiosClient.post(`/interviewer/candidates/${studentId}/schedule`, payload)).data; }
