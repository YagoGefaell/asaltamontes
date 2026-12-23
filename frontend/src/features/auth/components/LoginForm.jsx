import { useState } from "react";
import { useTranslation } from "react-i18next";
import Button from "../../../shared/forms/Button.jsx";
import Input from "../../../shared/forms/Input.jsx";
import "./LoginForm.css";

function LoginForm({ onSubmit, errorMessage }) {
  const { t } = useTranslation();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");

  const handleSubmit = (e) => {
    e.preventDefault();
    if (onSubmit) onSubmit({ username, password });
  };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <Input
        label={t("common.username")}
        type="text"
        value={username}
        onChange={(e) => setUsername(e.target.value.toLowerCase())}
        placeholder={t("common.usernamePlaceholder")}
        required
      />

      <Input
        label={t("common.password")}
        type="password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={errorMessage}
        required
      />

      <Button type="submit" variant="primary">
        {t("login.submit")}
      </Button>
    </form>
  );
}

export default LoginForm;