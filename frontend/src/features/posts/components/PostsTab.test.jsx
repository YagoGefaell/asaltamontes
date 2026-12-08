import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import PostsTab from "./PostsTab.jsx";

vi.mock("./PostCard", () => ({ default: ({ post }) => <div data-testid="post">{post.id}</div> }));

const empty = () => Promise.resolve({ items: [], nextBefore: null });
const renderTab = (props) =>
  render(<MemoryRouter><PostsTab panelId="p" tabId="t" fetchPage={empty} {...props} /></MemoryRouter>);

describe("PostsTab empty (T86b)", () => {
  it("is one line with a link when she can publish", async () => {
    renderTab({ emptyText: "Aún no has publicado nada.", emptyActionLabel: "Publica algo", emptyTo: "/posts/new" });

    const link = await screen.findByRole("link", { name: "Publica algo" });
    expect(link).toHaveAttribute("href", "/posts/new");
    expect(link.closest("p")).toHaveTextContent("Aún no has publicado nada. Publica algo");
    expect(link.closest("p").querySelector("svg")).toBeNull();
  });

  it("is only the line when she cannot", async () => {
    renderTab({ emptyText: "Aún no hay publicaciones.", emptyTo: "/posts/new" });

    expect(await screen.findByText("Aún no hay publicaciones.")).toBeInTheDocument();
    expect(screen.queryByRole("link")).not.toBeInTheDocument();
  });
});
