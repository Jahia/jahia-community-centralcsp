import { DocumentNode } from 'graphql'

describe('10 — SSRF rejection', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')

    const badUrls = [
        'http://127.0.0.1/admin',
        'http://192.168.1.1/',
        'http://[::1]/',
        'http://localhost/',
        'http://169.254.169.254/',
        'https://foo.local/',
    ]

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
    })

    badUrls.forEach(url => {
        it(`rejects ${url} with WEBHOOK_URL_NOT_ALLOWED and does not persist`, () => {
            // Take a snapshot of the current mask
            cy.apollo({ query: settingsQuery, variables: { siteKey } }).then((before: any) => {
                const beforeMask = before.data.centralCspSettings.webhookUrlMask

                cy.apollo({
                    mutation: updateMutation,
                    variables: { siteKey, webhookEnabled: true, webhookUrl: url },
                    errorPolicy: 'all',
                }).then((res: any) => {
                    const codes = (res.errors || []).map((e: any) => e?.extensions?.code)
                    expect(codes, `error codes for ${url}`).to.include('WEBHOOK_URL_NOT_ALLOWED')
                })

                cy.apollo({ query: settingsQuery, variables: { siteKey } }).then((after: any) => {
                    expect(after.data.centralCspSettings.webhookUrlMask).to.equal(beforeMask)
                })
            })
        })
    })
})
