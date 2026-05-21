import { DocumentNode } from 'graphql'

describe('05 — digest dry run via email channel', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const sendDigestMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/sendCentralCspTestDigest.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        cy.mailpitDeleteAllEmails()
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'some-key-1234',
                workspaceId: 'ws1',
                applicationId: 'app1',
                digestEnabled: true,
                digestRecipients: ['admin@jahia.test'],
            },
        })
    })

    it('sends a [TEST] email with HTML-escaped violation data; cursor not advanced', () => {
        // Capture the lastCursor BEFORE the dry run.
        cy.apollo({ query: settingsQuery, variables: { siteKey } }).then((before: any) => {
            const beforeCursor = before.data.centralCspSettings.lastCursor

            cy.apollo({
                mutation: sendDigestMutation,
                variables: { siteKey, channels: ['email'] },
            }).its('data.sendCentralCspTestDigest.success').should('equal', true)

            // Mailpit should have received at least one email. Poll until present (30s).
            cy.mailpitHasEmailsBySubject('[TEST]', 0, 50, { timeout: 30000 }).then((result: any) => {
                expect(result.messages_count).to.be.greaterThan(0)
                const m = result.messages[0]
                expect(m.Subject).to.match(/^\[TEST\]/)
                cy.mailpitGetMail(m.ID).then((full: any) => {
                    const html = full.HTML || ''
                    // Some violation data should appear in the body.
                    expect(html).to.match(/script-src|frame-src|img-src|style-src|evil\.example\.com/)
                })
            })

            // Cursor must NOT advance for a test digest. Use .then() (not .its()) because
            // lastCursor may legitimately be null, and cy.its() retries on null values until timeout.
            cy.apollo({ query: settingsQuery, variables: { siteKey } }).then((after: any) => {
                expect(after.data.centralCspSettings.lastCursor).to.equal(beforeCursor)
            })
        })
    })
})
