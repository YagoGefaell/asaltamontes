// src/features/auth/components/RegisterForm.jsx
import { useState } from "react";
import { useTranslation } from "react-i18next";
import Button from "../../../shared/forms/Button.jsx";
import Input from "../../../shared/forms/Input.jsx";
import "./RegisterForm.css";

export default function RegisterForm({
  onSubmit,
  emailErrorMessage,
  usernameErrorMessage,
  fullNameErrorMessage,
  passwordErrorMessage,
  confirmPasswordErrorMessage,
  beforeSubmit,
}) {
  const { t } = useTranslation();
  const [fullName, setFullName] = useState("");
  const [username, setUsername] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");

  const capitalizeWords = (text = "") =>
  text
    .toLowerCase()
    .trim()
    .split(" ")
    .filter(Boolean)
    .map(
      word => word.charAt(0).toUpperCase() + word.slice(1)
    )
    .join(" ");


  const handleSubmit = (e) => {
    e.preventDefault();
    if (onSubmit) onSubmit({ fullName: capitalizeWords(fullName), username: username.toLowerCase(), email: email.toLowerCase(), password, confirmPassword });
  };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <Input
        label={t("register.fullName")}
        type="text"
        value={fullName}
        onChange={(e) => setFullName(e.target.value)}
        error={fullNameErrorMessage}
        required
      />

      <Input
        label={t("common.username")}
        type="text"
        value={username}
        onChange={(e) => setUsername(e.target.value)}
        placeholder={t("common.usernamePlaceholder")}
        error={usernameErrorMessage}
        required
      />

      <Input
        label={t("common.email")}
        type="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        placeholder={t("common.emailPlaceholder")}
        error={emailErrorMessage}
        required
      />

      <Input
        label={t("common.password")}
        type="password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={passwordErrorMessage}
        required
      />

      <Input
        label={t("register.confirmPassword")}
        type="password"
        value={confirmPassword}
        onChange={(e) => setConfirmPassword(e.target.value)}
        error={confirmPasswordErrorMessage}
        required
      />

      {beforeSubmit}

      <Button type="submit" variant="primary">
        {t("common.createAccount")}
      </Button>
    </form>
  );
}
