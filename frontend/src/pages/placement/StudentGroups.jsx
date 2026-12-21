import {useEffect,useState} from "react";
import {Link} from "react-router-dom";
import {createStudentGroup,getStudentGroups,getStudentGroup,addStudentToGroup,removeStudentFromGroup,getEligibleStudents,getAvailableStudents} from "../../api/placementApi";
import {CareerPage,Notice} from "../../components/career/CareerUI";

export default function StudentGroups(){
 const [groups,setGroups]=useState([]),[eligible,setEligible]=useState({}),[selected,setSelected]=useState({}),[availableStudents,setAvailableStudents]=useState([]),[selectedStudentIds,setSelectedStudentIds]=useState([]);
 const [form,setForm]=useState({name:"",departments:"",academicYear:""}),[error,setError]=useState(""),[message,setMessage]=useState(""),[busy,setBusy]=useState(false);
 async function load(){
  try{
   const summaries=await getStudentGroups();
   const details=await Promise.all(summaries.map(g=>getStudentGroup(g.id)));
   setGroups(details);
   const choices=await Promise.all(details.map(async g=>[g.id,await getEligibleStudents(g.id)]));
   setEligible(Object.fromEntries(choices));
  }catch(e){setError(e.response?.data?.message||"Unable to load student groups");}
 }
 useEffect(()=>{
  let active=true;
  async function initialLoad(){
   try{
    const summaries=await getStudentGroups();
    const details=await Promise.all(summaries.map(g=>getStudentGroup(g.id)));
    const choices=await Promise.all(details.map(async g=>[g.id,await getEligibleStudents(g.id)]));
    if(active){
     setGroups(details);
     setEligible(Object.fromEntries(choices));
    }
   }catch(e){
    if(active)setError(e.response?.data?.message||"Unable to load student groups");
   }
  }
  initialLoad();
  return ()=>{active=false;};
 },[]);
 useEffect(()=>{
  const deps=form.departments.trim();
  if(!deps)return undefined;
  let active=true;
  getAvailableStudents(deps)
   .then(v=>{if(active)setAvailableStudents(v);})
   .catch(()=>{if(active)setAvailableStudents([]);});
  return()=>{active=false;};
 },[form.departments]);
 async function create(e){
  e.preventDefault();setError("");setMessage("");setBusy(true);
  try{
   const departments=form.departments.split(",").map(x=>x.trim()).filter(Boolean);
   if(!departments.length) throw new Error("Add at least one department.");
   await createStudentGroup({...form,departments:departments.join(","),studentIds:selectedStudentIds});
   setForm({name:"",departments:"",academicYear:""});setSelectedStudentIds([]);setMessage("Student group created.");await load();
  }catch(e){setError(e.response?.data?.message||e.message||"Could not create group");}finally{setBusy(false);}
 }
 async function add(groupId){
  if(!selected[groupId])return;
  setError("");setMessage("");
  try{await addStudentToGroup(groupId,Number(selected[groupId]));setSelected(v=>({...v,[groupId]:""}));setMessage("Student added to group.");await load();}
  catch(e){setError(e.response?.data?.message||"Could not add student");}
 }
 async function remove(groupId,studentId){
  try{await removeStudentFromGroup(groupId,studentId);setMessage("Student removed from group.");await load();}
  catch(e){setError(e.response?.data?.message||"Could not remove student");}
 }
 async function copyGroupLink(token){
  const link=`${window.location.origin}/student/join-group/${token}`;
  try{await navigator.clipboard.writeText(link);setMessage("Unique registered-user group link copied.");}
  catch{setError("Clipboard access was blocked. Copy this link manually: "+link);}
 }
 return <CareerPage title="Student group management" backTo="/placement" description="Create placement groups with one or more departments and add students from your college manually or through a unique registered-user link.">
 {error&&<Notice type="error">{error}</Notice>}{message&&<Notice>{message}</Notice>}
 <form className="career-card" onSubmit={create}>
  <h2>Create group</h2>
  <label>Group name<input required maxLength="140" value={form.name} onChange={e=>setForm({...form,name:e.target.value})} placeholder="2026 Engineering Batch"/></label>
  <label>Departments (comma-separated; one or more)<input required value={form.departments} onChange={e=>{const departments=e.target.value;setForm({...form,departments});if(!departments.trim()){setAvailableStudents([]);setSelectedStudentIds([]);}}} placeholder="CSE, IT, ECE"/></label>
  <label>Students to include (optional; Ctrl/Cmd-select multiple)
   <select multiple size={Math.min(6,Math.max(3,availableStudents.length))} value={selectedStudentIds} onChange={e=>setSelectedStudentIds(Array.from(e.target.selectedOptions,o=>o.value))}>
    {availableStudents.map(s=><option key={s.id} value={String(s.id)}>{s.id} · {s.name} · {s.department} · {s.placementStatus}</option>)}
   </select>
  </label>
  <p className="career-muted">Only registered students from your college and the selected departments are listed. You can also add students after creation or share the unique group link.</p>
  <label>Academic year<input value={form.academicYear} onChange={e=>setForm({...form,academicYear:e.target.value})} placeholder="2026-2027"/></label>
  <button className="career-button" disabled={busy}>{busy?"Creating…":"Create group"}</button>
 </form>
 <section className="career-card">
  <h2>Manage groups</h2>
  {!groups.length?<Notice>No groups yet. Create a group above.</Notice>:<div className="career-list">
   {groups.map(g=><article className="career-card" key={g.id}>
    <div className="career-row" style={{alignItems:"center",justifyContent:"space-between",gap:12}}>
     <div><h3>{g.name}</h3><p className="career-muted">{(g.departments||[g.department]).filter(Boolean).join(" · ")} · {g.academicYear||"Academic year not set"} · {g.studentCount} students</p></div>
     <div className="career-actions">
      <button type="button" className="career-button" onClick={()=>copyGroupLink(g.joinToken)}>Copy group link</button>
      <Link className="career-button" to={`/placement/groups/${g.id}/analytics`}>Open analytics</Link>
     </div>
    </div>
    <div className="career-actions" style={{alignItems:"end",gap:10}}>
     <label style={{flex:1}}>Add student from your college
      <select value={selected[g.id]||""} onChange={e=>setSelected(v=>({...v,[g.id]:e.target.value}))}>
       <option value="">Select student — ID · name · department · placement</option>
       {(eligible[g.id]||[]).map(s=><option key={s.id} value={s.id}>{s.id} · {s.name} · {s.department} · {s.placementStatus}</option>)}
      </select>
     </label>
     <button type="button" className="career-button" disabled={!selected[g.id]} onClick={()=>add(g.id)}>Add student</button>
    </div>
    <h4>Group members</h4>
    {(g.students||[]).map(student=><div className="career-row" key={student.studentId}>
     <span>{student.studentId} · {student.studentName} · {student.department||"Department unavailable"} · {student.placementStatus||"Status unavailable"}</span>
     <button className="career-button" type="button" onClick={()=>remove(g.id,student.studentId)}>Remove</button>
    </div>)}
   </article>)}
  </div>}
 </section>
 </CareerPage>;
}
