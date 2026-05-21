import { DocumentNode } from 'graphql'
import { createUser, deleteUser } from '@jahia/cypress'

describe('02 — permissions', () => {
    const siteKey = 'digitall'
    const editorLogin = 'ccsp-editor'
    const password = 'TestPassword1!'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        try { deleteUser(editorLogin) } catch (e) { /* ignore */ }
        createUser(editorLogin, password)
    })

    after(() => {
        cy.login()
        try { deleteUser(editorLogin) } catch (e) { /* ignore */ }
    })

    it('non-admin user is rejected with ACCESS_DENIED', () => {
        // cy.apollo defaults to Basic Auth as root (SUPER_USER_PASSWORD). To exercise the permission
        // check we must bind the Apollo client to the editor user's credentials explicitly.
        cy.apolloClient({ username: editorLogin, password })
        cy.apollo({
            query: settingsQuery,
            variables: { siteKey },
            errorPolicy: 'all',
        }).then((res: any) => {
            const codes = (res.errors || []).map((e: any) => e?.extensions?.code).filter(Boolean)
            const messages = (res.errors || []).map((e: any) => e.message || '').join(' ')
            // Either the typed code is surfaced, or the underlying AccessDeniedException is raised by the framework.
            cy.task('log', JSON.stringify({ where: 'query', codes, messages, errors: res.errors, data: res.data }, null, 2))
            cy.wrap(null).should(() => {
                expect(
                    codes.includes('ACCESS_DENIED') ||
                    /permission ?denied/i.test(messages)
                ).to.equal(true)
            })
        })
        cy.apollo({
            mutation: updateMutation,
            variables: { siteKey, applicationName: 'Forbidden' },
            errorPolicy: 'all',
        }).then((res: any) => {
            const codes = (res.errors || []).map((e: any) => e?.extensions?.code).filter(Boolean)
            const messages = (res.errors || []).map((e: any) => e.message || '').join(' ')
            cy.task('log', JSON.stringify({ where: 'mutation', codes, messages, errors: res.errors, data: res.data }, null, 2))
            cy.wrap(null).should(() => {
                expect(
                    codes.includes('ACCESS_DENIED') ||
                    /permission ?denied/i.test(messages)
                ).to.equal(true)
            })
        })
    })

    // it('admin user succeeds', () => {
    //     cy.login()
    //     cy.apollo({ query: settingsQuery, variables: { siteKey } })
    //         .its('data.centralCspSettings.siteKey')
    //         .should('equal', siteKey)
    // })
})
