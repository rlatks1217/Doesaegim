"use client";

import {
  Children,
  isValidElement,
  useEffect,
  useId,
  useState,
  type ReactNode,
} from "react";
import ReactMarkdown, { type Components } from "react-markdown";
import remarkGfm from "remark-gfm";
import styles from "./file.module.css";

type Drawn = { code: string; svg: string | null };

function MermaidBlock({ code }: { code: string }) {
  const rawId = useId();
  const [drawn, setDrawn] = useState<Drawn | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      let svg: string | null = null;
      const id = `mermaid-${rawId.replace(/[^a-zA-Z0-9]/g, "")}`;
      try {
        // mermaid는 크기가 커서 도식이 있을 때만 불러온다.
        const mermaid = (await import("mermaid")).default;
        mermaid.initialize({ startOnLoad: false, securityLevel: "strict" });
        // 문법이 틀리면 render가 오류 그림을 body에 남기므로, 먼저 parse로 걸러 낸다.
        await mermaid.parse(code);
        svg = (await mermaid.render(id, code)).svg;
      } catch {
        svg = null;
        // render 도중 실패하면 mermaid가 body에 붙인 임시 요소가 남는다.
        document.getElementById(`d${id}`)?.remove();
      }
      if (!cancelled) setDrawn({ code, svg });
    })();
    return () => {
      cancelled = true;
    };
  }, [code, rawId]);

  if (drawn === null || drawn.code !== code) {
    return <p className={styles.muted}>도식을 그리는 중…</p>;
  }
  if (drawn.svg === null) {
    return (
      <div>
        <p className={styles.error}>도식을 그리지 못했습니다.</p>
        <pre className={styles.codeBlock}>{code}</pre>
      </div>
    );
  }
  return (
    <div
      className={styles.mermaid}
      // securityLevel "strict"로 mermaid가 걸러 준 svg만 넣는다.
      dangerouslySetInnerHTML={{ __html: drawn.svg }}
    />
  );
}

function textOf(node: ReactNode): string {
  return Children.toArray(node)
    .map((c) => (typeof c === "string" || typeof c === "number" ? String(c) : ""))
    .join("");
}

const components: Components = {
  pre({ children }) {
    const child = Children.toArray(children)[0];
    if (isValidElement<{ className?: string; children?: ReactNode }>(child)) {
      const cls = child.props.className ?? "";
      if (/(^|\s)language-mermaid(\s|$)/.test(cls)) {
        return <MermaidBlock code={textOf(child.props.children).replace(/\n$/, "")} />;
      }
    }
    return <pre className={styles.codeBlock}>{children}</pre>;
  },
  a({ href, children }) {
    return (
      <a href={href} target="_blank" rel="noreferrer">
        {children}
      </a>
    );
  },
  img({ alt }) {
    return <span className={styles.muted}>{alt}</span>;
  },
};

export default function NoteBody({ body }: { body: string }) {
  return (
    <div className={styles.note}>
      {/* skipHtml: HTML(주석 포함)은 그리지 않는다. */}
      <ReactMarkdown remarkPlugins={[remarkGfm]} skipHtml components={components}>
        {body}
      </ReactMarkdown>
    </div>
  );
}
