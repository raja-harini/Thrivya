import { useNavigate } from "react-router-dom";

export default function LogoutButton() {
  const navigate = useNavigate();

  function handleLogout() {
    localStorage.removeItem("thrivyaToken");
    localStorage.removeItem("thrivyaUser");
    navigate("/home", { replace: true });
  }

  return (
    <button type="button" onClick={handleLogout} className="app-logout-button">
      Logout
    </button>
  );
}
