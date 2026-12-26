# Deployment

**Status: not deployed yet.** The Docker image was built and tested on a local machine. Follow
these steps to put it online. The same container serves the API and the frontend.

## Free option: Aiven (MySQL) and Render (application)

1. Push the repository to GitHub.
2. Create a free MySQL service at https://aiven.io. Copy host, port, user and
   password.
3. On https://render.com choose **New > Web Service**, select the repository and the **Docker** runtime.
4. Set the health check path to `/api/health` and add these environment variables:

   | Name | Value |
   | --- | --- |
   | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | the values from Aiven (the name is `defaultdb`) |
   | `JWT_SECRET` | output of `openssl rand -base64 48` |
   | `DEMO_PASSWORD` | a password for the demo accounts |
   | `PRODUCTION` | `true` |

   The connection to MySQL is encrypted, because the driver uses TLS when the server offers it.

5. The tables are updated every time the application starts. Load the demo data from your own computer
   (inside `backend/`, with the same environment variables):

   ```bash
   java -jar target/incidentmind.jar --seed
   ```

6. Create your own administrator (the password comes from the environment, not from the command):

   ```bash
   ADMIN_PASSWORD=your-long-password java -jar target/incidentmind.jar --create-admin=you@example.com
   ```

Check the current limits of the free plans before you start: free services usually sleep when
nobody uses them, and the first request after that is slow.

## Check the deployment

```bash
curl https://YOUR-APP.onrender.com/api/health
```

Expected: `{"status":"ok","database":"ok"}`. Then sign in with a demo account,
sign in as agent and open **Outbreaks**.
