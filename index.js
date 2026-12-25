import { createRequire } from "node:module";

// Entry point forwarder so `node index.js` from the project root boots Server/index.js
const require = createRequire(import.meta.url);
require("./Server/index.js");
