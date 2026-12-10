// Stand-in for the "server-only" marker package, which throws when imported outside the React
// server environment. Unit tests run plain Node, where server modules are safe to load.
export {};
