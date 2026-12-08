import {useEffect,useState} from "react";
import {useParams,Link} from "react-router-dom";
import {getInterviewerCandidate} from "../../api/interviewerApi";
import {CareerPage,Notice,StatusBadge} from "../../components/career/CareerUI";

export default function InterviewerCandidateProfilePage(){
  const {studentId}=useParams();
  const [data,setData]=useState(null),[error,setError]=useState(""),[showEvidence,setShowEvidence]=useState(false);
  useEffect(()=>{let active=true;getInterviewerCandidate(studentId).then(v=>{if(active)setData(v);}).catch(e=>{if(active)setError(e.response?.data?.message||"Candidate profile unavailable");});return()=>{active=false;};},[studentId]);
  const intel=data?.careerIntelligence||{};
  return <CareerPage title="Candidate career intelligence profile" backTo="/interviewer/candidates" description="Confidential profile generated from the candidate's latest available career data. Access is limited to the interviewer assigned to this student.">
    {error&&<Notice type="error">{error}</Notice>}
    {!data&&!error?<Notice>Loading candidate profile…</Notice>:data&&<>
      <section className="career-card">
        <div className="career-row"><div><h2>{data.studentName}</h2><p className="career-muted">Student ID: {data.studentId} · {data.targetRole||"Target role not recorded"}</p></div><StatusBadge value="CONFIDENTIAL"/></div>
        <div className="career-actions" style={{marginTop:16}}>
          <button type="button" className="career-button" onClick={()=>setShowEvidence(v=>!v)}>{showEvidence?"Hide claims, evidence & artifacts":"View claims, evidence & artifacts"}</button>
          <Link className="career-button" to={`/interviewer/candidates/${studentId}/questions`}>Generate questions</Link>
        </div>
      </section>
      <section className="career-card">
        <h2>Career intelligence overview</h2>
        <div className="career-grid">
          <article><p className="career-muted">Target role</p><strong>{intel.targetRole||"Not recorded"}</strong></article>
          <article><p className="career-muted">Skills with claims</p><strong>{intel.skillCount??0}</strong></article>
          <article><p className="career-muted">Projects</p><strong>{intel.projectCount??0}</strong></article>
          <article><p className="career-muted">Resume</p><strong>{intel.activeResume?`${intel.activeResume.fileName} · v${intel.activeResume.version}`:"No active resume"}</strong></article>
        </div>
        <h3>Current skill claims</h3>
        {!intel.skills?.length?<Notice>No current skill claims are available.</Notice>:<div className="career-tags">{intel.skills.map(s=><span className="career-badge" key={s}>{s}</span>)}</div>}
        <h3>Latest recorded skill-gap analysis</h3>
        {!intel.skillGaps?.length?<Notice>No saved skill-gap analysis is available for the selected role.</Notice>:intel.skillGaps.map((g,i)=><article key={`${g.skill}-${i}`} className="career-row" style={{padding:"10px 0",borderBottom:"1px solid #e2e8f0"}}><div><strong>{g.skill}</strong><p className="career-muted">{g.rationale||g.status}</p></div><div><strong>{Number(g.gapPercentage||0).toFixed(0)}% gap</strong><p className="career-muted">Priority {g.priority}</p></div></article>)}
        <p className="career-muted">Profile last updated: {intel.lastUpdated?new Date(intel.lastUpdated).toLocaleString():"Not recorded"}. ATS scores and extraction confidence are not treated as proof of competence.</p>
      </section>
      <section className="career-card">
        <h2>Projects and contributions</h2>
        {!data.projects?.length?<Notice>No student projects are available.</Notice>:data.projects.map(p=><article key={p.projectId} style={{padding:"12px 0",borderBottom:"1px solid #e2e8f0"}}><h3>{p.title}</h3><p>{p.description||"No description supplied."}</p>{p.evidence&&<p>{p.evidence}</p>}{p.repositoryUrl&&<p><a href={p.repositoryUrl} target="_blank" rel="noreferrer">Repository</a></p>}{p.demoUrl&&<p><a href={p.demoUrl} target="_blank" rel="noreferrer">Demo</a></p>}<p className="career-muted">Status: {p.status||"Not recorded"}</p></article>)}
      </section>
      {showEvidence&&<section className="career-card" id="claims-evidence">
        <h2>Claims, evidence and artifacts</h2>
        {!data.skillsAndEvidence?.length?<Notice>No skill claims are available.</Notice>:data.skillsAndEvidence.map(c=><article className="career-card" key={c.claimId}><div className="career-row"><h3>{c.skill}</h3><StatusBadge value={c.sourceType}/></div><p>{c.claimText||"No claim description supplied."}</p><p className="career-muted">Claim ID: {c.claimId}</p>{!c.artifacts?.length?<Notice>No artifacts submitted for this claim.</Notice>:c.artifacts.map(a=><div key={a.artifactId} style={{padding:"12px 0",borderTop:"1px solid #e2e8f0"}}><div className="career-row"><strong>{a.type} · Artifact #{a.artifactId}</strong><StatusBadge value={a.reviewOutcome}/></div><p>{a.description}</p>{a.contribution&&<p><strong>Claimed contribution:</strong> {a.contribution}</p>}{a.externalUrl&&<p><a href={a.externalUrl} target="_blank" rel="noreferrer">Open submitted evidence</a></p>}{a.locator&&<p className="career-muted">Locator: {a.locator}</p>}{a.reviewScope&&<p><strong>Reviewed scope:</strong> {a.reviewScope}</p>}{a.reviewLimitations&&<p><strong>Review limitations:</strong> {a.reviewLimitations}</p>}</div>)}</article>)}
      </section>}
      <Notice>{(data.limitations||[]).join(" ")}</Notice>
    </>}
  </CareerPage>;
}
