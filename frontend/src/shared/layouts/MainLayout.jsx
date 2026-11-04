import { Outlet, useLocation } from "react-router-dom";
import Navbar from "../ui/NavBar";
import { isFormRoute } from "./formRoutes";
import "./MainLayout.css";

export default function MainLayout() {
  const { pathname } = useLocation();
  const showNav = !isFormRoute(pathname);

  return (
    <div className={showNav ? "main-layout main-layout--with-nav" : "main-layout"}>
      <main>
        <Outlet />
      </main>
      {showNav && <Navbar />}
    </div>
  );
}
