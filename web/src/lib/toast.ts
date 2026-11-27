import { toast } from "sonner";

export type ShowToast = (message: string) => void;

/**
 * One toast at a time, replacing the last, like the prototype. Dismiss-then-show rather than reusing
 * an id: sonner drops an update that lands while the same-id toast is mid-dismissal.
 */
const show: ShowToast = (message) => {
  toast.dismiss();
  toast(message);
};

export const useToast = (): ShowToast => show;
