import { useState } from "react";
import Button from "../../../shared/forms/Button.jsx";
import Input from "../../../shared/forms/Input.jsx";
import "./LoginForm.css";

function LoginForm({ onSubmit, errorMessage }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");

  const handleSubmit = (e) => {
    e.preventDefault();
    if (onSubmit) onSubmit({ username, password });
  };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <Input
        label="Nombre de usuaria"
        type="text"
        value={username}
        onChange={(e) => setUsername(e.target.value.toLowerCase())}
        placeholder="Ej.: lucia_corre"
        required
      />

      <Input
        label="Contraseña"
        type="password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={errorMessage}
        required
      />

      <Button type="submit" variant="primary">
        Entrar
      </Button>
    </form>
  );
}

export default LoginForm;