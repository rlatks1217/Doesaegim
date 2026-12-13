"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import styles from "./TopNav.module.css";

const TABS = [
  { href: "/study", label: "학습 폴더" },
  { href: "/practice", label: "문제 풀기" },
  { href: "/review", label: "돌아보기" },
];

export default function TopNav() {
  const pathname = usePathname();
  const isActive = (href: string) =>
    pathname === href || pathname.startsWith(href + "/");

  return (
    <nav className={styles.nav}>
      <div className={styles.tabs}>
        {TABS.map((tab) => (
          <Link
            key={tab.href}
            href={tab.href}
            className={isActive(tab.href) ? styles.active : styles.tab}
            aria-current={isActive(tab.href) ? "page" : undefined}
          >
            {tab.label}
          </Link>
        ))}
      </div>
      <Link
        href="/settings"
        className={isActive("/settings") ? styles.active : styles.tab}
        aria-current={isActive("/settings") ? "page" : undefined}
      >
        설정
      </Link>
    </nav>
  );
}
