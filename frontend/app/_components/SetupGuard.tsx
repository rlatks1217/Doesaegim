"use client";

import { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { isSettingsResponse } from "../_lib/settings";

type Status = "checking" | "ok" | "error";

export default function SetupGuard({
  children,
}: {
  children: React.ReactNode;
}) {
  const pathname = usePathname();
  const router = useRouter();
  const [status, setStatus] = useState<Status>("checking");
  const onSettings = pathname === "/settings";

  useEffect(() => {
    if (onSettings || status === "ok") return;
    let cancelled = false;
    (async () => {
      try {
        const res = await fetch("/api/settings");
        const data: unknown = res.ok ? await res.json() : null;
        if (cancelled) return;
        if (!isSettingsResponse(data)) {
          setStatus("error");
        } else if (!data.configured) {
          router.replace("/settings");
        } else {
          setStatus("ok");
        }
      } catch {
        if (!cancelled) setStatus("error");
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [onSettings, status, router]);

  if (onSettings || status === "ok") return <>{children}</>;
  if (status === "error") {
    return (
      <p role="alert" style={{ padding: 24, color: "#b91c1c" }}>
        서버에 연결하지 못했습니다.
      </p>
    );
  }
  return <p style={{ padding: 24 }}>불러오는 중…</p>;
}
