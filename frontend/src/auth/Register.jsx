import { useState } from "react";
import {
  Link,
  useNavigate,
} from "react-router-dom";

import { registerUser, registerInterviewer } from "../api/authApi";
import "../styles/auth.css";

const ACCOUNT_ROLES = [
  {
    value: "STUDENT",
    label: "Student",
  },
  {
    value: "PLACEMENT_CELL",
    label: "College Placement Cell",
  },
  {
    value: "RECRUITER",
    label: "Recruiter",
  },
  {
    value: "TECH_INTERVIEWER",
    label: "Technical Interviewer",
  },
];

const INITIAL_FORM_DATA = {
  userName: "",
  email: "",
  password: "",
  accountRole: "STUDENT",
  organizationName: "",
  department: "",
  placementStatus: "UNPLACED",
};

/*
 * Allows Unicode letters with single ordinary spaces between
 * name parts. The HTML pattern attribute performs whole-value
 * matching. We use this RegExp directly for the submit validation.
 */
const NAME_PATTERN =
  /^[\p{L}]+(?: [\p{L}]+)*$/u;

function extractRegistrationError(error) {
  const responseData = error.response?.data;

  if (
    responseData?.errors &&
    typeof responseData.errors === "object" &&
    !Array.isArray(responseData.errors)
  ) {
    const fieldErrors = {};

    for (const [field, value] of Object.entries(
      responseData.errors
    )) {
      if (typeof value === "string") {
        fieldErrors[field] = value;
      } else if (Array.isArray(value)) {
        const messages = value.filter(
          (item) => typeof item === "string"
        );

        if (messages.length > 0) {
          fieldErrors[field] =
            messages.join(" ");
        }
      }
    }

    if (Object.keys(fieldErrors).length > 0) {
      return {
        message: Object.values(fieldErrors).join(" "),
        fieldErrors,
      };
    }
  }

  if (
    typeof responseData === "string" &&
    responseData.trim()
  ) {
    return {
      message: responseData,
      fieldErrors: {},
    };
  }

  if (
    typeof responseData?.message === "string" &&
    responseData.message.trim()
  ) {
    return {
      message: responseData.message,
      fieldErrors: {},
    };
  }

  if (!error.response && error.request) {
    return {
      message:
        "Unable to connect to the server. Check that the Spring Boot backend is running.",
      fieldErrors: {},
    };
  }

  return {
    message:
      "Registration failed. Please try again.",
    fieldErrors: {},
  };
}

export default function Register() {
  const navigate = useNavigate();

  const [formData, setFormData] = useState({
    ...INITIAL_FORM_DATA,
  });

  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [loading, setLoading] = useState(false);

  function handleChange(event) {
    const { name, value } = event.target;

    setFormData((previous) => ({
      ...previous,
      [name]: value,
    }));

    setFieldErrors((previous) => ({
      ...previous,
      [name]: "",
    }));

    setError("");
  }

  function validateForm() {
    const errors = {};
    const trimmedName = formData.userName.trim();

    if (!trimmedName) {
      errors.userName = "Full name is required.";
    } else if (!NAME_PATTERN.test(trimmedName)) {
      errors.userName =
        "Use letters only, with one space between name parts. Numbers and punctuation are not allowed.";
    } else if (trimmedName.length > 100) {
      errors.userName =
        "Name must not exceed 100 characters.";
    }

    if (!formData.email.trim()) {
      errors.email = "Email is required.";
    }

    /*
     * Do not trim a password. Spaces may intentionally be part
     * of a password.
     */
    if (formData.password.length < 8) {
      errors.password =
        "Password must contain at least 8 characters.";
    } else if (formData.password.length > 72) {
      errors.password =
        "Password must not exceed 72 characters.";
    }

    const validRole = ACCOUNT_ROLES.some(
      (role) =>
        role.value === formData.accountRole
    );

    if (!formData.organizationName.trim()) errors.organizationName = "Organization name is required.";
    if (["STUDENT", "TECH_INTERVIEWER"].includes(formData.accountRole) && !formData.department.trim()) errors.department = "Department is required.";
    if (formData.accountRole === "STUDENT" && !["PLACED", "UNPLACED"].includes(formData.placementStatus)) errors.placementStatus = "Select a valid placement status.";

    if (!validRole) {
      errors.accountRole =
        "Please select a valid account type.";
    }

    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();

    if (loading) {
      return;
    }

    setError("");
    setFieldErrors({});

    const validationErrors = validateForm();

    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setError(
        "Please correct the highlighted fields."
      );
      return;
    }

    setLoading(true);

    try {
      const payload = {
        userName: formData.userName.trim(),

        email: formData.email
          .trim()
          .toLowerCase(),

        password: formData.password,

        accountRole: formData.accountRole,
        organizationName: formData.organizationName.trim(),
        ...( ["STUDENT", "TECH_INTERVIEWER"].includes(formData.accountRole) ? { department: formData.department.trim() } : {}),
        ...(formData.accountRole === "STUDENT" ? { placementStatus: formData.placementStatus } : {}),
      };

      if (formData.accountRole === "TECH_INTERVIEWER") {
        await registerInterviewer({ ...payload, organizationName: formData.organizationName.trim() });
      } else {
        await registerUser(payload);
      }

      /*
       * Keep your intended flow:
       * registration succeeds → go to login.
       */
      navigate("/login", {
        replace: true,
        state: {
          message:
            "Registration successful. Please log in.",
        },
      });
    } catch (requestError) {
      /*
       * Avoid logging the complete Axios error because it may
       * contain request data such as the password.
       */
      const registrationError =
        extractRegistrationError(requestError);

      setError(registrationError.message);
      setFieldErrors(
        registrationError.fieldErrors
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="auth-page auth-register-page">
      <section className="auth-brand-panel" aria-label="Thrivya career intelligence platform">
        <div className="auth-brand-copy">
          <span className="auth-kicker">A SMARTER WAY TO GROW</span>
          <h2>Your journey.<br /><em>Your evidence.</em><br />Your opportunity.</h2>
          <p>Connect learning, skills, career insights and people through one purposeful platform.</p>
          <div className="auth-feature-pills"><span>Resume intelligence</span><span>Skill-gap insights</span><span>Career pathways</span><span>Evidence-led profiles</span></div>
        </div>
        <div className="auth-logo-stage"><div className="auth-logo-glow" /><img src="/thrivya-logo.webp" alt="THRIVYA official logo" /></div>
        <div className="auth-brand-footer"><span>LEARN WITH DIRECTION</span><i /> <span>GROW WITH PROOF</span></div>
      </section>
      <section className="auth-form-side">
      <section className="auth-card auth-register-card">
        <p className="brand">THRIVYA</p>

        <h1>Create your account</h1>

        <p className="auth-description">
          Register to begin your personalized career
          journey.
        </p>

        {error && (
          <div
            className="error-message"
            role="alert"
            aria-live="polite"
          >
            {error}
          </div>
        )}

        <form
          onSubmit={handleSubmit}
          aria-busy={loading}
        >
          <div className="form-group">
            <label htmlFor="userName">
              Full name
            </label>

            <input
              id="userName"
              name="userName"
              type="text"
              value={formData.userName}
              onChange={handleChange}
              placeholder="Example: Santhosh T"
              autoComplete="name"
              maxLength={100}
              pattern="[\p{L}]+( [\p{L}]+)*"
              title="Use letters only, with one space between name parts. Numbers and punctuation are not allowed."
              disabled={loading}
              required
              aria-invalid={
                Boolean(fieldErrors.userName)
              }
              aria-describedby={
                fieldErrors.userName
                  ? "userName-error"
                  : "userName-help"
              }
            />

            {fieldErrors.userName ? (
              <p
                id="userName-error"
                className="field-error"
              >
                {fieldErrors.userName}
              </p>
            ) : (
              <p
                id="userName-help"
                className="field-help"
              >
                Letters and single spaces only. For example:
                Santhosh T.
              </p>
            )}
          </div>

          <div className="form-group">
            <label htmlFor="email">
              Email
            </label>

            <input
              id="email"
              name="email"
              type="email"
              value={formData.email}
              onChange={handleChange}
              placeholder="Enter your email"
              autoComplete="email"
              maxLength={254}
              disabled={loading}
              required
              aria-invalid={
                Boolean(fieldErrors.email)
              }
              aria-describedby={
                fieldErrors.email
                  ? "email-error"
                  : undefined
              }
            />

            {fieldErrors.email && (
              <p
                id="email-error"
                className="field-error"
              >
                {fieldErrors.email}
              </p>
            )}
          </div>

          <div className="form-group">
            <label htmlFor="password">
              Password
            </label>

            <input
              id="password"
              name="password"
              type="password"
              value={formData.password}
              onChange={handleChange}
              placeholder="8 to 72 characters"
              autoComplete="new-password"
              minLength={8}
              maxLength={72}
              disabled={loading}
              required
              aria-invalid={
                Boolean(fieldErrors.password)
              }
              aria-describedby={
                fieldErrors.password
                  ? "password-error"
                  : undefined
              }
            />

            {fieldErrors.password && (
              <p
                id="password-error"
                className="field-error"
              >
                {fieldErrors.password}
              </p>
            )}
          </div>

          <div className="form-group">
            <label htmlFor="accountRole">
              Account type
            </label>

            <select
              id="accountRole"
              name="accountRole"
              value={formData.accountRole}
              onChange={handleChange}
              disabled={loading}
              required
              aria-invalid={
                Boolean(fieldErrors.accountRole)
              }
              aria-describedby={
                fieldErrors.accountRole
                  ? "accountRole-error"
                  : undefined
              }
            >
              {ACCOUNT_ROLES.map((role) => (
                <option
                  key={role.value}
                  value={role.value}
                >
                  {role.label}
                </option>
              ))}
            </select>

            {fieldErrors.accountRole && (
              <p
                id="accountRole-error"
                className="field-error"
              >
                {fieldErrors.accountRole}
              </p>
            )}
          </div>

          <div className="form-group">
            <label htmlFor="organizationName">{["STUDENT", "PLACEMENT_CELL"].includes(formData.accountRole) ? "College / Institution name" : "Company / Hiring organization"}</label>
            <input id="organizationName" name="organizationName" value={formData.organizationName} onChange={handleChange} maxLength={180} required disabled={loading} placeholder={["STUDENT", "PLACEMENT_CELL"].includes(formData.accountRole) ? "Enter your college name" : "Enter your company name"} />
            {fieldErrors.organizationName && <p className="field-error">{fieldErrors.organizationName}</p>}
          </div>

          {["STUDENT", "TECH_INTERVIEWER"].includes(formData.accountRole) && (
            <div className="form-group">
              <label htmlFor="department">Department</label>
              <input id="department" name="department" value={formData.department} onChange={handleChange} maxLength={120} required disabled={loading} placeholder="e.g. CSE, IT, ECE" />
              {fieldErrors.department && <p className="field-error">{fieldErrors.department}</p>}
            </div>
          )}

          {formData.accountRole === "STUDENT" && (
            <div className="form-group">
              <label htmlFor="placementStatus">Placement status</label>
              <select id="placementStatus" name="placementStatus" value={formData.placementStatus} onChange={handleChange} required disabled={loading}>
                <option value="UNPLACED">Unplaced</option>
                <option value="PLACED">Placed</option>
              </select>
              {fieldErrors.placementStatus && <p className="field-error">{fieldErrors.placementStatus}</p>}
            </div>
          )}

          <button
            type="submit"
            className="primary-button"
            disabled={loading}
          >
            {loading
              ? "Creating account..."
              : "Register"}
          </button>
        </form>

        <p className="auth-footer">
          Already have an account?{" "}
          <Link
            to="/login"
            className="secondary-link"
          >
            Login here
          </Link>
        </p>
      </section>
      <p className="auth-side-note">Already part of Thrivya? Sign in to continue.</p>
      </section>
    </main>
  );
}