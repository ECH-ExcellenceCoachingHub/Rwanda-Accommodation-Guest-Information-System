import type { Metadata } from "next";
/*
 * Inter, as recommended by the Government of Rwanda websites guideline (RISA). Bundled from npm and
 * served from this origin: no font CDN at runtime and no internet access needed at build time.
 */
import "@fontsource-variable/inter";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "RAGIS", template: "%s · RAGIS" },
  description: "Rwanda Accommodation and Guest Information System",
  robots: { index: false, follow: false },
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
