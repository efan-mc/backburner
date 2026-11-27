import type { ReactNode } from "react";
import { Toaster } from "sonner";

/** sonner, unstyled and dressed in the prototype's toast look (see .tr-toast in index.css). */
export function ToastProvider({ children }: { children: ReactNode }) {
  return (
    <>
      {children}
      <Toaster
        position="bottom-center"
        visibleToasts={1}
        duration={2200}
        offset={28}
        mobileOffset={20}
        toastOptions={{ unstyled: true, classNames: { toast: "tr-toast" } }}
      />
    </>
  );
}
