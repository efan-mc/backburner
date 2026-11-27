import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { lazy, Suspense } from "react";
import { Route, Routes } from "react-router";
import { ToastProvider } from "./components/ToastProvider";
import { Landing } from "./pages/Landing";
import { Lost } from "./pages/Lost";

// The member pages carry Motion and the card stack; the landing page doesn't need them up front.
const MemberPage = lazy(() => import("./pages/Member").then((m) => ({ default: m.MemberPage })));

const queryClient = new QueryClient({
  defaultOptions: { queries: { refetchOnWindowFocus: false, staleTime: 30_000 } },
});

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <Suspense fallback={<div className="screen" aria-busy="true" />}>
          <Routes>
            <Route path="/" element={<Landing />} />
            <Route path="/m/:memberId" element={<MemberPage />} />
            <Route path="*" element={<Lost />} />
          </Routes>
        </Suspense>
      </ToastProvider>
    </QueryClientProvider>
  );
}
