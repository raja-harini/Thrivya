import {useEffect,useState} from "react";
import {Link,useParams} from "react-router-dom";
import {joinPlacementGroup} from "../../api/placementApi";
import {CareerPage,Notice} from "../../components/career/CareerUI";

export default function JoinPlacementGroup(){
 const {token}=useParams();const [status,setStatus]=useState("joining");const [message,setMessage]=useState("");
 useEffect(()=>{let active=true;joinPlacementGroup(token).then(r=>{if(active){setStatus("joined");setMessage(`You joined ${r.groupName}.`);}}).catch(e=>{if(active){setStatus("error");setMessage(e.response?.data?.message||"This group link is invalid or you are not eligible to join.");}});return()=>{active=false;};},[token]);
 return <CareerPage title="Join placement group" backTo="/student" description="Only authenticated Thrivya student accounts belonging to the group's college and included departments can join.">
  {status==="joining"&&<Notice>Checking your account and group eligibility…</Notice>}
  {status==="joined"&&<><Notice>{message}</Notice><Link className="career-button" to="/student">Return to dashboard</Link></>}
  {status==="error"&&<Notice type="error">{message}</Notice>}
 </CareerPage>;
}
