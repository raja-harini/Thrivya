import {useEffect,useState} from "react";
import {useParams,Link} from "react-router-dom";
import {getInterviewerCandidate,saveInterviewFeedback} from "../../api/interviewerApi";
import {CareerPage,Notice} from "../../components/career/CareerUI";

const initial={overallRating:3,technicalStrengths:"",improvementAreas:"",recommendation:"HOLD",limitations:"Assessment is limited to this interview and the selected career-profile evidence."};
const storageKey=id=>`thrivya_interview_question_feedback_${id}`;
function readSelected(id){try{return JSON.parse(sessionStorage.getItem(storageKey(id))||"[]");}catch{return[];}}
export default function InterviewFeedbackPage(){
  const {studentId}=useParams();
  const [candidate,setCandidate]=useState(null),[form,setForm]=useState(initial),[selectedByStudent,setSelectedByStudent]=useState({}),[error,setError]=useState(""),[message,setMessage]=useState(""),[saving,setSaving]=useState(false);
  const selected = selectedByStudent[studentId] ?? readSelected(studentId);
  useEffect(()=>{let active=true;getInterviewerCandidate(studentId).then(v=>{if(active)setCandidate(v);}).catch(e=>{if(active)setError(e.response?.data?.message||"Candidate is not assigned to this interviewer");});return()=>{active=false;};},[studentId]);
  const artifacts=(candidate?.skillsAndEvidence||[]).flatMap(c=>(c.artifacts||[]).map(a=>({...a,skill:c.skill})));
  function updateQuestion(id,key,value){setSelectedByStudent(old=>{const current=old[studentId] ?? readSelected(studentId);const next=current.map(q=>q.id===id?{...q,[key]:value}:q);sessionStorage.setItem(storageKey(studentId),JSON.stringify(next));return {...old,[studentId]:next};});}
  function removeQuestion(id){setSelectedByStudent(old=>{const current=old[studentId] ?? readSelected(studentId);const next=current.filter(q=>q.id!==id);sessionStorage.setItem(storageKey(studentId),JSON.stringify(next));return {...old,[studentId]:next};});}
  async function submit(e){
    e.preventDefault();setError("");setMessage("");setSaving(true);
    try{
      await saveInterviewFeedback(studentId,{...form,evidenceArtifactIds:selectedArtifacts,questionFeedback:selected.map(q=>({questionId:q.id||"",topic:q.topic||"",question:q.question||"",expected:q.expected||"",given:q.given||"",improve:q.improve||""}))});
      sessionStorage.removeItem(storageKey(studentId));setSelectedByStudent(old=>({...old,[studentId]:[]}));setMessage("Interview feedback published. The student can view it from the Interviewer Feedback section of their dashboard.");
    }catch(e){setError(e.response?.data?.message||"Unable to save feedback");}
    finally{setSaving(false);}
  }
  const [selectedArtifacts,setSelectedArtifacts]=useState([]);
  return <CareerPage title="Submit interview feedback" backTo={`/interviewer/candidates/${studentId}/questions`} description="Record the overall interview assessment and optional question-by-question observations. Feedback is separate from skill verification.">
    {error&&<Notice type="error">{error}</Notice>}{message&&<Notice type="success">{message}</Notice>}
    {!candidate&&!error?<Notice>Loading assigned candidate…</Notice>:candidate&&<>
      <section className="career-card"><h2>{candidate.studentName} · Student ID {candidate.studentId}</h2><p>{candidate.targetRole||"Target role not recorded"}</p><Link to={`/interviewer/candidates/${studentId}/profile`}>Review career intelligence profile</Link></section>
      <form className="career-card career-form" onSubmit={submit}>
        <h2>Overall assessment</h2>
        <label>Overall rating (1–5)<input type="number" min="1" max="5" required value={form.overallRating} onChange={e=>setForm({...form,overallRating:Number(e.target.value)})}/></label>
        <label>Technical strengths<textarea required minLength="5" value={form.technicalStrengths} onChange={e=>setForm({...form,technicalStrengths:e.target.value})}/></label>
        <label>Improvement areas<textarea required minLength="5" value={form.improvementAreas} onChange={e=>setForm({...form,improvementAreas:e.target.value})}/></label>
        <label>Recommendation<select value={form.recommendation} onChange={e=>setForm({...form,recommendation:e.target.value})}><option value="STRONG_YES">Strong yes</option><option value="YES">Yes</option><option value="HOLD">Hold</option><option value="NO">No</option></select></label>
        <label>Assessment limitations<textarea required minLength="10" value={form.limitations} onChange={e=>setForm({...form,limitations:e.target.value})}/></label>
        <section>
          <h2>Question-specific feedback <span className="career-muted">(optional)</span></h2>
          <p className="career-muted">Questions added from the question-generation page appear here. You can record what was expected, what the candidate gave, and what could be improved. Remove any question that should not be part of the feedback.</p>
          {!selected.length?<Notice>No questions have been added. Return to question generation and use “Add to feedback” beside relevant questions.</Notice>:selected.map((q,i)=><article className="career-skill" key={q.id||i}>
            <div className="career-row"><strong>Question {i+1} · {q.topic||"Interview"} </strong><button type="button" className="career-button career-button-danger" onClick={()=>removeQuestion(q.id)}>Remove</button></div>
            <p>{q.question}</p>
            <label>What was expected?<textarea value={q.expected||""} onChange={e=>updateQuestion(q.id,"expected",e.target.value)} placeholder="Expected concepts, approach or reasoning…"/></label>
            <label>What did the candidate give?<textarea value={q.given||""} onChange={e=>updateQuestion(q.id,"given",e.target.value)} placeholder="Summarize the candidate's answer…"/></label>
            <label>What should be improved?<textarea value={q.improve||""} onChange={e=>updateQuestion(q.id,"improve",e.target.value)} placeholder="Specific improvement suggestions…"/></label>
          </article>)}
        </section>
        <section>
          <h2>Career-profile artifacts considered <span className="career-muted">(optional)</span></h2>
          {!artifacts.length?<Notice>No submitted artifacts are available to reference.</Notice>:artifacts.map(a=><label className="career-check" key={a.artifactId}><input type="checkbox" checked={selectedArtifacts.includes(a.artifactId)} onChange={e=>setSelectedArtifacts(old=>e.target.checked?[...old,a.artifactId]:old.filter(x=>x!==a.artifactId))}/><span>{a.skill} · {a.type} · {a.description} ({a.reviewOutcome})</span></label>)}
        </section>
        <button className="career-button" disabled={saving}>{saving?"Publishing…":"Publish feedback to student"}</button>
      </form>
    </>}
  </CareerPage>;
}
