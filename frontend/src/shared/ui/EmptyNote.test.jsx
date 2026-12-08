import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import EmptyNote from "./EmptyNote.jsx";

const renderNote = (props) => render(<MemoryRouter><EmptyNote {...props} /></MemoryRouter>);

describe("EmptyNote (T86b)", () => {
  it("is one line of text with a link to the action", () => {
    renderNote({ text: "Aún no hay quedadas.", actionLabel: "Sé la primera en organizar una", to: "/events/new" });

    const note = screen.getByText(/Aún no hay quedadas\./);
    expect(note.tagName).toBe("P");
    expect(note).toHaveTextContent("Aún no hay quedadas. Sé la primera en organizar una");
    expect(screen.getByRole("link", { name: "Sé la primera en organizar una" })).toHaveAttribute("href", "/events/new");
  });

  it("uses a button when the action opens something in the same screen", () => {
    const onAction = vi.fn();
    renderNote({ text: "Aún no tienes conversaciones.", actionLabel: "Crea un grupo", onAction });

    fireEvent.click(screen.getByRole("button", { name: "Crea un grupo" }));
    expect(onAction).toHaveBeenCalledTimes(1);
  });

  it("is only the text when there is nothing to do", () => {
    const { container } = renderNote({ text: "Aún no hay más miembros." });

    expect(container.querySelector("p")).toHaveTextContent(/^Aún no hay más miembros\.$/);
    expect(screen.queryByRole("link")).not.toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
