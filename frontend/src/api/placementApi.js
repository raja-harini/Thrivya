import axiosClient from "./axiosClient";
export async function getStudentGroups(){return (await axiosClient.get("/placement/groups")).data;}
export async function getStudentGroup(groupId){return (await axiosClient.get(`/placement/groups/${groupId}`)).data;}
export async function createStudentGroup(payload){return (await axiosClient.post("/placement/groups",payload)).data;}
export async function addStudentToGroup(groupId,studentId){return (await axiosClient.post(`/placement/groups/${groupId}/students/${studentId}`)).data;}
export async function removeStudentFromGroup(groupId,studentId){return axiosClient.delete(`/placement/groups/${groupId}/students/${studentId}`);}
export async function getGroupAnalytics(groupId){return (await axiosClient.get(`/placement/groups/${groupId}/analytics`)).data;}


export async function getEligibleStudents(groupId, filters = {}) { return (await axiosClient.get(`/placement/groups/${groupId}/eligible-students`, { params: filters })).data; }
export async function joinPlacementGroup(token) { return (await axiosClient.post(`/student/groups/join/${token}`)).data; }
export async function getAvailableStudents(departments, placementStatus) { return (await axiosClient.get("/placement/students", { params: { departments, ...(placementStatus ? { placementStatus } : {}) } })).data; }
