import type { Metadata } from "next";
import TopNav from "./_components/TopNav";
import SetupGuard from "./_components/SetupGuard";
import "./globals.css";

export const metadata: Metadata = {
  title: "Doesaegim",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko">
      <body>
        <TopNav />
        <main style={{ padding: 24, maxWidth: 800 }}>
          <SetupGuard>{children}</SetupGuard>
        </main>
      </body>
    </html>
  );
}
