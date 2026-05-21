import { DocumentNode } from 'graphql'

describe('04 — violations list pagination', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const violationsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspViolations.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'some-key-1234',
                workspaceId: 'ws1',
                applicationId: 'app1',
            },
        })
    })

    it('paginates with nextCursor; final page has no nextCursor', () => {
        cy.apollo({ query: violationsQuery, variables: { siteKey, limit: 3 } })
            .its('data.centralCspViolations')
            .then((page1: any) => {
                expect(page1.data).to.have.length(3)
                expect(page1.nextCursor).to.be.a('string').and.not.empty
                const cursor = page1.nextCursor

                cy.apollo({ query: violationsQuery, variables: { siteKey, after: cursor, limit: 3 } })
                    .its('data.centralCspViolations')
                    .should((page2: any) => {
                        expect(page2.data).to.have.length.greaterThan(0)
                        // Page 2 (final) has no nextCursor (null)
                        expect(page2.nextCursor == null || page2.nextCursor === '').to.equal(true)
                    })
            })
    })
})
