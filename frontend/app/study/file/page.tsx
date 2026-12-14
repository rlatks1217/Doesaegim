import { Suspense } from "react";
import StudyFileView from "./StudyFileView";

export default function Page() {
  return (
    <Suspense fallback={<p>불러오는 중…</p>}>
      <StudyFileView />
    </Suspense>
  );
}
