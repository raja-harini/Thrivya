import {useEffect,useState} from "react";
import {Link,useParams} from "react-router-dom";
import {generateInterviewQuestions} from "../../api/interviewerApi";
import {CareerPage,Notice} from "../../components/career/CareerUI";

const storageKey=id=>`thrivya_interview_question_feedback_${id}`;
function readSelected(id){try{return JSON.parse(sessionStorage.getItem(storageKey(id))||"[]");}catch{return[];}}
export default function QuestionGenerationPage(){
  const {studentId}=useParams();
  const [questions,setQuestions]=useState([]),[selected,setSelected]=useState(()=>readSelected(studentId)),[error,setError]=useState(""),[loading,setLoading]=useState(false),[generatedAt,setGeneratedAt]=useState(null);
  async function generate(){setLoading(true);setError("");try{const rows=await generateInterviewQuestions(studentId);setQuestions(Array.isArray(rows)?rows:[]);setGeneratedAt(new Date());}catch(e){setError(e.response?.data?.message||"Unable to generate candidate-specific questions");}finally{setLoading(false);}}
  useEffect(()=>{setSelected(readSelected(studentId));generate();},[studentId]);
  function add(q){setSelected(old=>{if(old.some(x=>x.id===q.id))return old;const next=[...old,{...q,expected:"",given:"",improve:""}];sessionStorage.setItem(storageKey(studentId),JSON.stringify(next));return next;});}
  return <CareerPage title="Candidate-specific interview questions" backTo="/interviewer/candidates" description="A fresh question set is generated from the candidate's current profile, claims, selected role and projects each time you generate. Review every question in context.">
    {error&&<Notice type="error">{error}</Notice>}
    <section className="career-card">
      <div className="career-row"><div><strong>{questions.length} questions generated</strong><p className="career-muted">Latest generation: {generatedAt?generatedAt.toLocaleString():"Loading…"}</p></div><button className="career-button" type="button" disabled={loading} onClick={generate}>{loading?"Generating…":"Generate new random set"}</button></div>
      <p className="career-muted">At least 50 questions are generated. The endpoint reloads the candidate's latest profile data on each request; regenerating may produce a different order and question mix.</p>
      <div className="career-actions"><Link className="career-button" to={`/interviewer/candidates/${studentId}/feedback`}>Submit interview feedback ({selected.length} selected)</Link></div>
    </section>
    {loading&&!questions.length&&<Notice>Generating at least 50 candidate-specific questions…</Notice>}
    {questions.map((q,i)=><article className="career-card" key={q.id||i}>
      <div className="career-row"><strong>Q{i+1}. {q.topic} · {q.type}</strong><button type="button" className="career-button" disabled={selected.some(x=>x.id===q.id)} onClick={()=>add(q)}>{selected.some(x=>x.id===q.id)?"Added to feedback":"Add to feedback"}</button></div>
      <p>{q.question}</p><p className="career-muted">{q.source}</p>
    </article>)}
  </CareerPage>;
}
