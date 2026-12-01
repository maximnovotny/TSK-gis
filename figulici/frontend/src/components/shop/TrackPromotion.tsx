"use client";

import { useEffect } from "react";
import { track } from "@/lib/analytics";

export function TrackPromotion({ id, name }: { id: string; name: string }) {
  useEffect(() => {
    track("view_promotion", { promotion_id: id, promotion_name: name });
  }, [id, name]);
  return null;
}
